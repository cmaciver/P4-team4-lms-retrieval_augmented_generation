# P4 RAG assistant

Answers LMS questions from approved documents, with sources. Needs Python 3.12 or newer.

## Set up

Run these from `p4-rag-assistant`.

Windows PowerShell:

```powershell
python -m venv .venv
.\.venv\Scripts\Activate.ps1
python -m pip install -r requirements.txt
Copy-Item .env.example .env
```

macOS/Linux:

```bash
python -m venv .venv
source .venv/bin/activate
python -m pip install -r requirements.txt
cp .env.example .env
```

Set `JWT_SECRET` in `.env` to the same value as `JWT_SECRET` in `infrastructure/docker/.env`. The app won't
start without it.

Set `DB_PASSWORD` in `.env`, and use the same password in `DATABASE_URL`.

## Database

```
docker compose up -d
python -m alembic upgrade head
```

`python -m alembic downgrade base` drops every table and its data. Local use only.

## Run

```
python -m uvicorn app.main:app --reload
```

- Health: http://localhost:8000/health
- API docs: http://localhost:8000/docs (off when `APP_ENV=production`)

## Check

```
python -m ruff check .
python -m ruff format --check .
python -m mypy
python -m pytest
python -m alembic check
```

Start the database before running pytest. The tests make their own database, `p4rag_test`, on the same server and
rebuild it on every run. They never touch the data in `p4rag`. `alembic check` compares `app/models.py` with the tables.

## Shared contracts

`app/contracts.py` holds the types that the modules pass to each other, plus `FakeEmbedder` and `FakeLlm` for
tests. `CLAUDE.md` has the agreed version. Tell the team before changing one.
