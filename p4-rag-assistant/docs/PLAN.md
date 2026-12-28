# P4 plan: five people, 46 one-prompt tasks

Written 2026-12-28 from the design guide, the P4 context notes and the P3 code. No code exists yet.
The split and the names are **suggestions until the team agrees**.

## Who does what
The guide has six modules for six people. With five of us, the sixth (evaluation, P3 integration, metrics) is shared out:
the P3 client goes to search, the chat page to answers, and evaluation and metrics to the person doing chunks and vectors.

| Area | Guide module | Owns | Suggested | Why | Tasks |
|---|---|---|---|---|---|
| **PLAT** | M5, platform | API skeleton, login check, errors, CI, Docker, gateway route, AWS | Cammy | Owns P3's gateway and infrastructure | 10 |
| **ING** | M1 | Upload, file checks, text extraction, worker, reindex | Hashim | Ran two services in P3; this area has the most moving parts | 8 |
| **RET** | M3, part of M6 | Database, access rules, search, sample documents | Chris | Database design is already done | 9 |
| **RAG** | M4, part of M5 | LLM, prompt, citations, "I don't know", follow-ups, chat page | Jakob | Owns the P3 service with AI quiz drafting | 8 |
| **QUAL** | M2, M6 | Chunks, vectors, evaluation, metrics, dashboards | Sathvik | Owns P3's monitoring | 9 |
| **TEAM** | all | Full run-through test, release checklist and demo | Everyone | | 2 |

PLAT is the biggest area if AWS is required. In that case, move PLAT-9 to whoever finishes stage 2 first.

Everyone also writes 8 test questions (QUAL-3) and reviews one other person's pull requests.

## Order
Stages follow the guide's Weeks 10, 11 and 12. Calendar dates still need confirming.

| Stage | PLAT | ING | RET | RAG | QUAL | Demo at the end |
|---|---|---|---|---|---|---|
| **1. Documents in** | 1, 2, 3, 4 | 1, 2, 3, 4, 5 | 1, 2, 3, 4, 8 | 1, 2 | 1, 2 | Upload a document and see its status, chunks and vectors |
| **2. Answers out** | 5, 6 | 6 | 5, 6 | 3, 4, 5, 7, 8 | 3, 6 | Ask in the P3 site; get a cited answer, and a "not covered" one |
| **3. Prove and ship** | 7, 8, 9, 10 | 7, 8 | 7, 9 | 6 | 4, 5, 7, 8, 9 | Full demo with measured quality |

**First day:** RET-1 (Chris) and PLAT-1 (Cammy) start together. Both add to `requirements.txt` and `.env.example`, so merge RET-1 first and let PLAT-1 add to it.
Once PLAT-1 is merged, everyone can work in parallel using the shared types and fakes. RET-8 (sample documents) and RAG-7 (chat page) can start right away.

**The path everything waits on:** PLAT-1 → RET-2 → RET-3 → ING-5 → QUAL-4 → QUAL-5 → RET-9 → QUAL-9. If someone is stuck on one of these, help them first.

RAG has little in stage 1 and a lot in stage 2, so Jakob can start RAG-7 with sample replies during stage 1.

## Decisions we need
| # | Question | Who answers | Suggested answer | Blocks |
|---|---|---|---|---|
| 1 | When is the demo? | Trainer | | Dates for each stage |
| 2 | Is AWS EKS required, and who pays? The guide's first page lists EKS, but section 9.8 says the provider isn't decided | Trainer | If not required, drop PLAT-8, 9, 10 and ING-8 and demo with Docker | Stage 3 |
| 3 | Which LLM and embedding provider may we use, and is there a key? | Trainer | One hosted OpenAI-compatible provider. Ollama is the free fallback, but may be too slow for the 20-second limit | QUAL-2, real answers |
| 4 | Is the split above OK? | Team | Yes | Everything |
| 5 | Separate repo or a folder in P3's? | Team | Separate repo `p4-rag-assistant`, as the guide lays it out. Gateway, chat page and dashboard changes go to P3's repo | First commit |
| 6 | Who may upload? | Team | Admins anything; trainers only for courses they teach | ING-2 |
| 7 | Upload limits | Team | 10 MB and 200 pages | ING-1, ING-4 |
| 8 | How long do chats and deleted documents last? | Team | Chats 24 hours. Deleted documents are hidden, not erased | RAG-5 |

## Choices already made in this plan
Raise these if you disagree; they're easy to change now and hard later.
- **The gateway sends `/api/v1/ask`, `/documents` and `/reindex` straight to P4.** These are the guide's paths and none clash with P3's routes. It replaces the earlier `/api/v1/assistant/**` idea, which needed path rewriting.
- **The gateway uses a fixed address for P4, not Eureka.** It's one setting and avoids a Python Eureka client.
- **The jobs table is the queue.** No Kafka or Redis in P4.
- **P4 checks the login token's audience** (`p4-rag-api`) as well as its signature, issuer (`p3-lms`) and expiry. P3's tokens have carried both since 2026-12-28.
- **`course_id` is a number,** as in P3, not text as in the guide's example.
- **Chunk ids include part of the document id,** because the guide's format clashes when two courses use the same file name.
- **No vector index yet;** exact search is enough for a demo-sized set.
- **Left out:** LangGraph, MCP, reranking and private learner data. The guide calls these optional or out of scope. No upload page either: we upload through Swagger or the sample-document script.

## Assumptions and changes from the guide
The design guide decides what's in scope. This section lists every place we know of where the plan assumes, adds, changes or misses something.
The guide itself separates source requirements (P4-F01 to P4-F13, the API paths and the security rules) from its own "proposed design",
which it says the team may adapt.

### Requirements and the tasks that cover them
| Requirement | Tasks |
|---|---|
| F01 Document ingestion | ING-1 to ING-6 |
| F02 Chunking | QUAL-1, QUAL-5 |
| F03 Embeddings | QUAL-2 |
| F04 Retrieval | RET-3, RET-4, RET-9 |
| F05 Grounded answers | RAG-1, RAG-2, RAG-4 |
| F06 Citations | RAG-3 |
| F07 Saying "not covered" | RAG-3 |
| F08 Conversation context | RAG-5 |
| F09 FastAPI | PLAT-1, PLAT-3, ING-2, ING-6, RAG-4 |
| F10 P3 integration | RET-5, PLAT-6, RAG-7 |
| F11 Access control | PLAT-2, RET-4, RET-6, RET-7 |
| F12 Evaluation | QUAL-3, QUAL-4, QUAL-9 |
| F13 Monitoring | QUAL-6, QUAL-7 |

### In the guide but not in a task yet
| Guide item | Section | Suggested home |
|---|---|---|
| Speed test with several users at once | 13.1 | QUAL-9 |
| Citations that link to the document in P3 | 5.4 | RAG-7. P3 has no page for these files, so we show document, page and section as text |
| Virus scan on uploads, "where available" | 6.3 | ING-1, or agree to skip it |
| Deleting a document (the guide has a DELETED status but no delete path) | 4.3 | ING-6 |
| Retention and deletion of files, chats and audit records | 6.5 | Decision 8, then ING-6 and RAG-5 |
| Separate Dev, QA, Staging and Production, promoting one image | 9.1, 9.7 | PLAT-10 covers one deployment only |
| Software parts list (SBOM), autoscaling, gradual rollout, secret rotation | 9.3, 9.5, 9.7, 10 | PLAT-7 and PLAT-10, if AWS is required |

### Changed from the guide's proposed design
| Guide | This plan | Why |
|---|---|---|
| Six people | Five; module 6 is shared out | Team size |
| Course id is text | A number | P3 uses numbers |
| Chunk id `java-guide-v3-p004-c02` | Adds part of the document id | Two files with the same name clash |
| Version stored on the document; reindex updates it | Separate versions table; reindex makes a new version | The old version stays searchable meanwhile |
| Access policy table | None; uses the token, P3 and each document's visibility | P3 already holds the rules |
| Visibility: course, trainer, learner-private | All, course, trainer | General policies need "all". Private learner data needs approval |
| Evaluation questions and metrics in Week 12 | Started in stage 2 | Leaves time to act on results |

### Added: not in the guide
| Addition | Can we drop it? |
|---|---|
| Sample documents and upload script (RET-8) | Keep the documents; evaluation needs some. The script is optional |
| Shared types and fakes (in PLAT-1) | Not advised; they let five people work at once |
| Course list remembered for 60 seconds (in RET-6) | Yes |
| Only RET writes migrations; everyone writes 8 test questions | Yes, these are only working rules |

### Numbers we picked
10 MB and 200 pages per upload, 24-hour chats, 12 seconds for the LLM and 18 in total, 60-second course cache, 3 tries per job,
40 test questions (the guide says 30 to 50), and 3, 5 and 8 results compared. The guide gives no values for the others, apart from 5 results as an example default.

### Assumed, not confirmed
- Who does what, and the reasons given for it.
- Admins may upload anything, and trainers only for their own courses. The guide only says uploaders need permission.
- P4 has its own repo.
- The AI provider works like OpenAI's API.
- Each task fits in one prompt. None has been tried yet.

## Working together
- One person per card. Small pull requests, one reviewer, green checks, merged often.
- Only change `app/contracts.py` after telling the group, because everyone builds against it.
- Only RET adds migrations, so the numbers don't clash. Ask Chris for a column.
- Access rules are never "added later". They are part of search from the first version.

## Main risks
| Risk | What we do |
|---|---|
| Answers take longer than the gateway's 20 seconds | 12-second LLM limit, 18 seconds in total, short context |
| Gateway cuts off a user after 100 requests a minute, and P4's calls to P3 count too | Course lists are cached for 60 seconds |
| Someone dropped from a course can still see its documents for up to 60 seconds | Accepted for the demo; the cache time is a setting |
| P4 and P3 share the token-signing secret, so a leak from P4 affects both | Keep it in the secret store, never in logs or images |
| AWS costs or setup overrun | Decide question 2 early; the Docker demo works without it |
