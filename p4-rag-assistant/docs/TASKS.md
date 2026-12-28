# Task cards

Each card is sized for one prompt. Start a fresh Claude Code session in the `p4-rag-assistant` folder and paste, with your task id:

```
Do task RET-1 from docs/TASKS.md. Follow CLAUDE.md. First tell me in a few lines what you'll build and anything
that's unclear, then build it with tests, run the checks and show me the results. Stop when this task is done.
```

Tasks marked **[P3 repo]** are done in `p3-lms-microservices`: open Claude Code there and paste the card's text into the prompt.
"Needs" lists tasks that must be merged first. Where a card says "use the fake", you don't have to wait for the real part.

## PLAT: API and platform

### PLAT-1 · Project skeleton and shared types
- **Stage:** 1
- **Needs:** nothing
- **Build:** `pyproject.toml` (Ruff, mypy, pytest), the folders in CLAUDE.md, an app factory, settings read from `.env`, `GET /health`, and `app/contracts.py` with every shared type, protocol and fake. Also `app/schemas/ask.py` and `documents.py` with the request and response shapes. Add new packages to `requirements.txt` and new settings to `.env.example` without removing RET-1's lines.
- **Done when:** the app starts, `/health` returns 200, `/docs` opens, and Ruff, mypy and pytest pass.

### PLAT-2 · Login token check
- **Stage:** 1
- **Needs:** PLAT-1
- **Build:** `app/core/security.py`: `get_current_principal` (HS256 only, issuer `p3-lms`, audience `p4-rag-api`, expiry and `sub` required) and `require_role(...)`. The secret comes from `JWT_SECRET`, and the app refuses to start without one.
- **Done when:** tests show 401 for a missing, expired, wrongly signed, wrong-issuer and `alg: none` token, 403 for the wrong role, and a real P3 token works.

### PLAT-3 · Errors, request ids and safe logs
- **Stage:** 1
- **Needs:** PLAT-1
- **Build:** one error handler giving the shape and statuses in CLAUDE.md (bad input is 400, not 422), a request id added to every response and log line, and JSON logs. Production mode turns off `/docs`.
- **Done when:** tests cover each status, a crash returns no details, and a test proves tokens and question text never reach the logs.

### PLAT-4 · Automatic checks on every pull request
- **Stage:** 1
- **Needs:** PLAT-1, RET-1
- **Build:** a GitHub Actions workflow running Ruff, mypy, the migration and pytest against a pgvector database, plus dependency and secret scans.
- **Done when:** a pull request shows all checks, and a deliberately broken test turns it red.

### PLAT-5 · Docker for the API and worker
- **Stage:** 2
- **Needs:** PLAT-1, RET-1 (the worker needs ING-5)
- **Build:** a non-root `Dockerfile`, and compose services for the migration, API and worker with a shared volume for uploaded files. An optional compose file joins the running P3 network (`lms-p3_lms-network`) under the name `p4-rag`.
- **Done when:** `docker compose up` starts everything healthy from an empty database, and the image contains no `.env`.

### PLAT-6 · Gateway route [P3 repo]
- **Stage:** 2
- **Needs:** PLAT-5
- **Build:** one route in `platform/api-gateway/src/main/resources/application.yaml` sending `/api/v1/ask`, `/api/v1/documents/**` and `/api/v1/reindex` to `${P4_RAG_URI:http://p4-rag:8000}`, with its own circuit breaker and the shared retry like the other routes. Login is already required for these paths.
- **Done when:** with both stacks running, asking through `localhost:8080` works with a login and gives 401 without one, and the P3 gateway tests still pass.

### PLAT-7 · Kubernetes setup (Helm)
- **Stage:** 3
- **Needs:** PLAT-5
- **Build:** a Helm chart with separate API and worker deployments, a migration job, health probes, memory and CPU limits, network rules, and one values file per environment. Secrets are referenced, never written in.
- **Done when:** `helm lint` passes and the chart runs on a local cluster (kind or Docker Desktop).

### PLAT-8 · AWS network and cluster (Terraform)
- **Stage:** 3
- **Needs:** the trainer's answer on AWS
- **Build:** Terraform for the network, EKS, ECR (image storage) and IAM roles, with encrypted remote state. **Plan only:** a person reviews the cost and runs `apply`.
- **Done when:** `terraform validate` and an IaC scan pass, and the plan has been reviewed.

### PLAT-9 · AWS database, files and secrets (Terraform)
- **Stage:** 3
- **Needs:** PLAT-8
- **Build:** Terraform for a private RDS Postgres with pgvector and backups, a private S3 bucket, and Secrets Manager entries (names only, no values). **Plan only**, as above.
- **Done when:** the plan shows nothing publicly reachable and no secret values.

### PLAT-10 · Deploy to AWS
- **Stage:** 3
- **Needs:** PLAT-4, PLAT-7, PLAT-9, ING-8
- **Build:** a workflow that builds the image once, scans it, tags it with the commit, pushes it to ECR and deploys with Helm after manual approval. Add a smoke test and rollback steps in `docs/RUNBOOK.md`.
- **Done when:** the smoke test passes on EKS and a rollback has been tried once.

## ING: getting documents in

### ING-1 · File checks and storage
- **Stage:** 1
- **Needs:** PLAT-1
- **Build:** `file_checks.py` (allow PDF, Markdown, TXT and HTML; check the extension and the real content; size limit from settings) and `storage.py` (a `FileStorage` interface plus a local-folder version that makes up its own file names).
- **Done when:** tests refuse a renamed `.exe`, an empty file, an oversized file and a `../` name, and accept one of each good type.

### ING-2 · Upload endpoint
- **Stage:** 1
- **Needs:** ING-1, RET-2, PLAT-2 (RET-5 for the trainer's course check; use a fake until then)
- **Build:** `POST /api/v1/documents`. Admins may upload anything; trainers only COURSE or TRAINER documents for a course they teach. Compute the checksum; the same file for the same name, course and visibility is a duplicate, and a changed file becomes a new version. Save the document, version, job and audit row together.
- **Done when:** tests cover new, duplicate, changed, unauthorised and invalid uploads, and a good one returns 202.

### ING-3 · Read text, Markdown and HTML
- **Stage:** 1
- **Needs:** PLAT-1
- **Build:** `extraction.extract` for the three types, returning `TextBlock`s that keep the section heading. HTML drops scripts, styles, hidden elements and comments.
- **Done when:** tests check headings are kept, scripts and hidden text are gone, and odd character encodings don't crash it.

### ING-4 · Read PDFs
- **Stage:** 1
- **Needs:** PLAT-1
- **Build:** PDF support in `extraction.extract`, one block per page with its page number, plus page-count and time limits. A PDF with no text (a scan) fails with a clear error code.
- **Done when:** page numbers match a real multi-page PDF, and broken, password-protected and scanned files fail cleanly.

### ING-5 · Background worker
- **Stage:** 1
- **Needs:** ING-2, ING-3, RET-3 (use fakes for QUAL-1 and QUAL-2 until they land)
- **Build:** `ingestion_worker.py`: take one job safely (`FOR UPDATE SKIP LOCKED`), extract, chunk, embed, save, then make the version live. Retry temporary failures up to 3 times with a wait, and pick up jobs left running by a crash.
- **Done when:** an upload goes from QUEUED to INDEXED, two workers never take the same job, and a failure halfway leaves the old version searchable.

### ING-6 · Status and reindex
- **Stage:** 2
- **Needs:** ING-5
- **Build:** `GET /api/v1/documents/{id}` and `POST /api/v1/reindex`. Reindex makes a new version of the same file and skips the duplicate check; on a failed document it works as the retry. Someone who may not manage a document gets 404.
- **Done when:** the status shows version and chunk count, reindexing twice is harmless, and the old version answers questions until the new one is ready.

### ING-7 · Hostile upload tests
- **Stage:** 3
- **Needs:** ING-4, ING-6
- **Build:** security tests for fake file types, oversized and zip-bomb-style PDFs, path tricks, malicious HTML, and learners trying to upload, reindex or read a status. Fix what they find.
- **Done when:** every case is refused with the right status and no file or database row is left behind.

### ING-8 · Store files in S3
- **Stage:** 3
- **Needs:** ING-1, the trainer's answer on AWS
- **Build:** an S3 version of `FileStorage`, chosen by a setting, using the pod's AWS role rather than access keys.
- **Done when:** the same storage tests pass against the local folder and a mocked S3.

## RET: database, access and search

### RET-1 · Database and first migration
- **Stage:** 1
- **Needs:** nothing
- **Build:** the files in `docs/DATABASE.md` exactly as written, following its setup steps.
- **Done when:** `alembic upgrade head` creates 9 tables (8 plus `alembic_version`), and `downgrade base` then `upgrade head` works again.

### RET-2 · Python classes for the tables
- **Stage:** 1
- **Needs:** RET-1, PLAT-1
- **Build:** `app/models.py` matching the migration, `app/core/db.py` for sessions, and a pytest setup that runs tests against a real, separate Postgres database and cleans up between tests.
- **Done when:** a test saves and reads each table, and `alembic check` finds no differences between the classes and the tables. Tests never touch the development database.

### RET-3 · Save chunks and make a version live
- **Stage:** 1
- **Needs:** RET-2
- **Build:** `save_chunks` and `activate_version` in `vector_store.py`. Saving twice gives the same result. Going live is one transaction, and refuses a version with missing chunks or vectors, or one older than the live version.
- **Done when:** tests cover saving twice, a missing vector, an older version, and a failure halfway leaving the old version live.

### RET-4 · Search that respects access
- **Stage:** 1
- **Needs:** RET-3
- **Build:** `vector_store.search(session, query_vector, scope, top_k, model, model_version, course_id=None)` using the query in `docs/DATABASE.md`.
- **Done when:** tests with hand-made vectors check the order, and that a learner, a learner with no courses, a trainer and an admin each see exactly the right documents. Deleted and not-yet-live documents never appear.

### RET-5 · Ask P3 which courses someone has
- **Stage:** 2
- **Needs:** PLAT-1
- **Build:** `p3_client.py`: `enrolled_course_ids(token)` and `taught_course_ids(token)`, reading every page and keeping only CONFIRMED and COMPLETED enrollments. Short timeout, one retry, and a clear error when P3 is down.
- **Done when:** tests with a fake P3 cover two pages, ignored statuses, 401, 429 and a timeout, and one manual run works against `make demo`.

### RET-6 · Access rules and the retrieve function
- **Stage:** 2
- **Needs:** RET-4, RET-5, PLAT-2 (use the fake embedder until QUAL-2)
- **Build:** `access.resolve_scope` (cached per user for 60 seconds; someone with two roles gets both sets of courses) and `retrieval.retrieve`: work out access, embed the question, search, and drop weak matches using a distance limit from settings. A `course_id` the caller can't see gives 403, whether or not that course exists.
- **Done when:** tests cover all three roles, someone with two roles, the 403, and P3 being down giving 503 instead of results.

### RET-7 · Break-in tests
- **Stage:** 3
- **Needs:** RET-6, ING-6, RAG-5
- **Build:** `tests/security/` checks through the real API: another course's documents, trainer-only documents, fake role or tenant fields in the body, another person's session and an enrollment that is still pending or was rejected.
- **Done when:** every attempt fails, and removing the access filter from the query makes the tests go red.

### RET-8 · Sample documents
- **Stage:** 1
- **Needs:** nothing to write them; ING-2 to load them
- **Build:** 8 to 10 short made-up documents in `sample-docs/` matching P3's demo courses, plus general policies and one trainer-only guide. Cover all four file types and include one updated version. Add a script that logs in to P3, finds the demo course ids and uploads them.
- **Done when:** the documents contain no real people or copied text, `sample-docs/README.md` lists who may see each one, and running the script twice adds nothing new.

### RET-9 · Best number of results
- **Stage:** 3
- **Needs:** QUAL-4, QUAL-5
- **Build:** run the evaluation with `TOP_K` of 3, 5 and 8 and a few distance limits. Write the comparison in `docs/evaluation/top-k.md` and set the winner as the default.
- **Done when:** the table shows whether the right source was found, abstentions and speed for each setting, and explains the choice.

## RAG: answers and chat

### RAG-1 · Connect to the LLM
- **Stage:** 1
- **Needs:** PLAT-1
- **Build:** `llm.py`: a LangChain client for any OpenAI-compatible provider, set by `LLM_BASE_URL`, `LLM_API_KEY` and `LLM_MODEL`. Timeout of 12 seconds, no retry after a timeout, and 503 when the provider is down.
- **Done when:** tests cover success, timeout, rate limit and outage without calling a real provider, and one manual call works.

### RAG-2 · Prompt and context
- **Stage:** 1
- **Needs:** PLAT-1
- **Build:** `prompts.py`: the evidence-only instructions from section 4.7 of the design guide, and a function that lays out chunks with their ids inside clear markers, best first, within a token limit. Give the prompt a version number.
- **Done when:** tests check the limit, that every included chunk has its id, and that a document containing fake markers can't escape its block.

### RAG-3 · Check citations and say "I don't know"
- **Stage:** 2
- **Needs:** RAG-2
- **Build:** `citations.py`: read the cited ids from the LLM's text, keep only ids that were really retrieved, and fill in document, page and section from our data. No chunks, no valid citation or an "insufficient evidence" reply gives a standard "not covered" answer with `grounded: false`.
- **Done when:** tests cover valid, invented, missing and mixed citations, and no evidence.

### RAG-4 · The ask endpoint
- **Stage:** 2
- **Needs:** RAG-1, RAG-3, PLAT-2, PLAT-3 (use a fake `retrieve` until RET-6)
- **Build:** `rag.py` and `POST /api/v1/ask`: retrieve, build the prompt, call the LLM, check citations, reply. Skip the LLM call when nothing was found. Keep the total under 18 seconds.
- **Done when:** tests cover a good answer, a "not covered" answer, a provider outage and a slow provider.

### RAG-5 · Follow-up questions
- **Stage:** 2
- **Needs:** RAG-4, RET-2
- **Build:** `conversations.py`: create sessions, load the last few messages within a token limit, and expire sessions after `SESSION_TTL_HOURS`. Someone else's or an expired session gives 404. Use history to understand the follow-up, both for search and for the answer, but never as evidence.
- **Done when:** "and how long does it take?" works after a first question, and tests cover ownership, expiry and the limit.

### RAG-6 · Trick-document tests
- **Stage:** 3
- **Needs:** RAG-5, ING-5
- **Build:** tests with documents and questions that try to change the rules, reveal the prompt, fake a citation or pull in another course's content. Fix what they find.
- **Done when:** the automatic tests pass with the fake LLM, and results from the real model are written down in `docs/evaluation/prompt-injection.md`.

### RAG-7 · Chat page [P3 repo]
- **Stage:** 2
- **Needs:** nothing to build with sample replies; PLAT-6 to run for real
- **Build:** in `frontend/lms`: an `assistant.service.ts` using `apiFetch`, types matching P4's API, an Assistant page with messages, input and citations, and a link in the navigation for logged-in users.
- **Done when:** lint and build pass, and a learner can ask a question and see the document, page and section it came from.

### RAG-8 · Chat errors and accessibility [P3 repo]
- **Stage:** 2
- **Needs:** RAG-7, RAG-5
- **Build:** loading and retry states; separate messages for 401, 403, 429, 503 and a timeout; a clear "not covered" look; follow-ups using the session id, and a new-chat button that also recovers from an expired session. Works by keyboard and screen reader.
- **Done when:** each state has been seen in the browser, and answers are shown as text so a document can't inject HTML.

## QUAL: chunks, quality and monitoring

### QUAL-1 · Cut text into chunks
- **Stage:** 1
- **Needs:** PLAT-1
- **Build:** `chunking.chunk` with LangChain's recursive splitter; size and overlap come from settings (start at 900 and 150). Chunks never cross pages. Ids look like `java-guide-1a2b3c4d-v3-p004-c02`: short name, first 8 characters of the document id, version, page, chunk number.
- **Done when:** the same input always gives the same ids, page and section are kept, and two files with the same name don't clash.

### QUAL-2 · Turn text into vectors
- **Stage:** 1
- **Needs:** PLAT-1, the model decision
- **Build:** `embeddings.py` for any OpenAI-compatible provider, set by the `EMBEDDING_*` settings: batches, a timeout, retries while indexing, and a check that every vector has the same length. Record the model and version.
- **Done when:** tests pass without a real provider, and one manual run shows related sentences scoring closer than unrelated ones.

### QUAL-3 · 40 test questions
- **Stage:** 2
- **Needs:** the RET-8 documents (its upload script can come later), 8 questions from each person
- **Build:** `tests/evaluation/cases.jsonl` in the format of section 7.3 of the design guide: about 25 answerable, 10 not covered and 5 access or trick questions, across all roles. Add a check that every expected document exists.
- **Done when:** there are 40 valid cases, and someone other than the author has checked each one.

### QUAL-4 · Evaluation runner
- **Stage:** 3
- **Needs:** QUAL-3, RAG-4, ING-5
- **Build:** a script that runs every case and records whether the right source was found (Recall@k, MRR), citation validity, abstentions, speed and tokens, plus the model, prompt and settings used. Leave blank columns for people to mark correctness and unsupported claims.
- **Done when:** one command writes a results file and a readable summary, and a few cases can be run alone to save cost.

### QUAL-5 · Best chunk size
- **Stage:** 3
- **Needs:** QUAL-4, ING-6
- **Build:** compare three chunk sizes and overlaps, reindexing for each, and write `docs/evaluation/chunking.md`.
- **Done when:** the comparison is measured, and the best setting becomes the default. RET-9 uses that setting.

### QUAL-6 · Metrics
- **Stage:** 2
- **Needs:** PLAT-3, RAG-4, ING-5
- **Build:** the metrics in section 8.2 of the design guide, on `/metrics` for the API and a separate port for the worker.
- **Done when:** a question and an upload change the right numbers, and no label contains an id or question text.

### QUAL-7 · Dashboard and alerts [P3 repo]
- **Stage:** 3
- **Needs:** QUAL-6, PLAT-5
- **Build:** add P4 to P3's Prometheus, a Grafana dashboard (traffic, errors, speed, chunks found, "not covered" rate, tokens, jobs), and alerts for errors, slowness, a job backlog and provider outages.
- **Done when:** real traffic shows on every panel, and stopping the LLM connection fires an alert.

### QUAL-8 · Tracing
- **Stage:** 3
- **Needs:** RAG-4, PLAT-5
- **Build:** OpenTelemetry for web requests, database, search and LLM steps, sent to P3's Tempo, continuing the trace the gateway started.
- **Done when:** one question shows as one trace from the gateway to the LLM, with no question or document text in it.

### QUAL-9 · Quality report
- **Stage:** 3
- **Needs:** QUAL-5, RET-9, RAG-6
- **Build:** run the final evaluation, have two people mark correctness and unsupported claims, and write `docs/evaluation/REPORT.md` with measured results, known weak spots and cost per question.
- **Done when:** every number traces back to a saved run.

## TEAM: finish together

### TEAM-1 · Full run-through test
- **Stage:** 3
- **Needs:** RAG-8, PLAT-6, ING-6, RET-8
- **Build:** one automated test: log in through P3, upload, wait for INDEXED, ask, check the citation, ask something not covered, and check another learner can't see it.
- **Done when:** it passes from a clean start with one command.

### TEAM-2 · Release checklist and demo
- **Stage:** 3
- **Needs:** everything else
- **Build:** `docs/RELEASE.md`: each requirement P4-F01 to P4-F13 with a link to its proof, the checklist from section 13.2 of the design guide, and a demo script with a backup plan for when the LLM is down.
- **Done when:** the team has rehearsed the demo once from a clean start.
