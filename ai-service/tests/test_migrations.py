from alembic import command
from alembic.config import Config
from sqlalchemy import create_engine, inspect

from app import models  # noqa: F401
from app.db import Base


def test_alembic_migration_creates_exactly_the_tables_and_columns_of_the_models(tmp_path, monkeypatch):
    """Garantit que la migration (utilisée en production sur MySQL) reste synchronisée avec les modèles."""
    url = f"sqlite:///{tmp_path / 'migrated.db'}"
    monkeypatch.setenv("DATABASE_URL", url)
    config = Config("alembic.ini")
    command.upgrade(config, "head")

    inspector = inspect(create_engine(url))
    migrated = {t for t in inspector.get_table_names() if t != "alembic_version"}
    assert migrated == set(Base.metadata.tables)
    for name, table in Base.metadata.tables.items():
        assert {c["name"] for c in inspector.get_columns(name)} == {c.name for c in table.columns}, name
