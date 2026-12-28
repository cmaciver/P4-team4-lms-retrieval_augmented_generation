from dataclasses import replace

import pytest

from app import contracts as c

LEARNER = c.Principal("lena", "org-a", frozenset({c.Role.LEARNER}), access_token="secret-token")
TRAINER = c.Principal("tina", "org-a", frozenset({c.Role.TRAINER}))
ADMIN = c.Principal("ada", "org-a", frozenset({c.Role.ADMIN}))
OTHER_TENANT = c.Principal("ada", "org-b", frozenset({c.Role.ADMIN}))
NO_ROLES = c.Principal("lena", "org-a", frozenset())

P3 = c.FakeP3Client({"lena": [1], "tina": [1]})
POLICY = c.FakeAccessPolicy(P3)

JAVA = c.Scope("org-a", c.Visibility.COURSE, 1)
PYTHON = c.Scope("org-a", c.Visibility.COURSE, 2)
WHOLE_TENANT = c.Scope("org-a", c.Visibility.COURSE)
TRAINER_ONLY = c.Scope("org-a", c.Visibility.TRAINER, 1)
LENAS = c.Scope("org-a", c.Visibility.LEARNER_PRIVATE, 1, owner_id="lena")
NO_OWNER = c.Scope("org-a", c.Visibility.LEARNER_PRIVATE, 1)


def test_fakes_match_their_protocols() -> None:
    """mypy does the real check here."""
    verifier: c.TokenVerifier = c.FakeTokenVerifier({})
    p3: c.P3Client = c.FakeP3Client()
    policy: c.AccessPolicy = c.FakeAccessPolicy(p3)
    extractor: c.TextExtractor = c.FakeTextExtractor()
    chunker: c.Chunker = c.FakeChunker()
    embedder: c.Embedder = c.FakeEmbedder()
    vectors: c.VectorStore = c.FakeVectorStore()
    repository: c.DocumentRepository = c.FakeDocumentRepository()
    storage: c.ObjectStorage = c.FakeObjectStorage()
    queue: c.IngestionQueue = c.FakeIngestionQueue()
    documents: c.DocumentService = c.FakeDocumentService()
    retriever: c.Retriever = c.FakeRetriever(policy)
    llm: c.LLMClient = c.FakeLLMClient()
    conversations: c.ConversationStore = c.FakeConversationStore()
    rag: c.RagService = c.FakeRagService()
    fakes = [verifier, p3, policy, extractor, chunker, embedder, vectors, repository]
    fakes += [storage, queue, documents, retriever, llm, conversations, rag]

    protocols = [
        name
        for name, value in vars(c).items()
        if isinstance(value, type) and getattr(value, "_is_protocol", False) and name != "Protocol"
    ]
    assert {type(fake).__name__ for fake in fakes} == {f"Fake{name}" for name in protocols}


@pytest.mark.anyio
@pytest.mark.parametrize(
    ("principal", "readable"),
    [
        (LEARNER, {JAVA, WHOLE_TENANT, LENAS}),
        (TRAINER, {JAVA, WHOLE_TENANT, TRAINER_ONLY}),
        (ADMIN, {JAVA, PYTHON, WHOLE_TENANT, TRAINER_ONLY}),
        (OTHER_TENANT, set()),
        (NO_ROLES, set()),
    ],
)
async def test_access_filter(principal: c.Principal, readable: set[c.Scope]) -> None:
    access = await POLICY.filter_for(principal)
    scopes = {JAVA, PYTHON, WHOLE_TENANT, TRAINER_ONLY, LENAS, NO_OWNER}

    assert {scope for scope in scopes if access.allows(scope)} == readable


@pytest.mark.anyio
async def test_course_filter_narrows_and_never_widens() -> None:
    admin = (await POLICY.filter_for(ADMIN)).for_course(1)
    assert admin.allows(JAVA)
    assert not admin.allows(PYTHON)

    with pytest.raises(c.AccessDeniedError):
        (await POLICY.filter_for(LEARNER)).for_course(2)


@pytest.mark.anyio
async def test_fakes_index_and_search_a_document() -> None:
    service = c.FakeDocumentService()
    text = b"Java training needs basic programming."
    document = await service.submit(
        c.NewDocument("java.md", text, c.SourceType.COURSE_MATERIAL, c.Visibility.COURSE, 1),
        ADMIN,
    )
    embedder, store = c.FakeEmbedder(), c.FakeVectorStore()

    async def index(version: int) -> None:
        current = replace(document, version=version)
        chunks = c.FakeChunker().split(current, c.FakeTextExtractor().extract(text, "java.md"))
        vectors = await embedder.embed_documents([chunk.text for chunk in chunks])
        await store.upsert(
            [
                c.EmbeddedChunk(chunk, vector, embedder.model)
                for chunk, vector in zip(chunks, vectors, strict=True)
            ]
        )

    async def search(principal: c.Principal) -> list[str]:
        query = await embedder.embed_query("java training")
        found = await store.search(query, await POLICY.filter_for(principal), top_k=5)
        return [item.chunk.chunk_id for item in found]

    await index(1)
    assert await search(LEARNER) == []

    await store.activate_version("doc-1", 1)
    await index(2)
    assert await search(LEARNER) == ["doc-1-v1-c01"]
    assert await search(OTHER_TENANT) == []

    await store.activate_version("doc-1", 2)
    assert await search(LEARNER) == ["doc-1-v2-c01"]

    await store.delete_document("doc-1")
    assert await search(LEARNER) == []


@pytest.mark.anyio
async def test_document_service_checks_role_and_tenant() -> None:
    service = c.FakeDocumentService()
    new = c.NewDocument("a.md", b"a", c.SourceType.LEARNING_POLICY, c.Visibility.COURSE)
    with pytest.raises(c.AccessDeniedError):
        await service.submit(new, LEARNER)

    document = await service.submit(new, ADMIN)
    with pytest.raises(c.NotFoundError):
        await service.get(document.document_id, OTHER_TENANT)
    with pytest.raises(c.NotFoundError):
        await service.reindex([document.document_id, "missing"], ADMIN)
    assert (await service.get(document.document_id, ADMIN)).status is c.DocumentStatus.QUEUED


@pytest.mark.anyio
async def test_sessions_belong_to_one_user() -> None:
    store = c.FakeConversationStore()
    turn = c.ConversationTurn("q", "a")
    await store.append("s1", LEARNER, turn)

    assert await store.history("s1", LEARNER) == [turn]
    with pytest.raises(c.NotFoundError):
        await store.history("s1", TRAINER)
    with pytest.raises(c.NotFoundError):
        await store.append("s1", TRAINER, turn)


def test_access_token_is_not_in_repr() -> None:
    assert "secret-token" not in repr(LEARNER)
