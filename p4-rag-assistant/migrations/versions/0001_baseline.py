"""baseline tables"""
from pathlib import Path

from alembic import op

revision = "0001"
down_revision = None
branch_labels = None
depends_on = None

SQL_FILE = Path(__file__).parents[1] / "sql" / "0001_baseline.sql"


def upgrade() -> None:
    op.get_bind().exec_driver_sql(SQL_FILE.read_text(encoding="utf-8"))


def downgrade() -> None:
    op.get_bind().exec_driver_sql(
        "DROP TABLE IF EXISTS audit_events, conversation_messages, conversations, "
        "ingestion_jobs, chunk_embeddings, chunks, document_versions, documents CASCADE"
    )
