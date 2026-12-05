from functools import lru_cache
from pathlib import Path

import jwt
from fastapi import Depends, HTTPException, Request
from fastapi.security import HTTPAuthorizationCredentials, HTTPBearer
from pydantic import BaseModel

from app.config import Settings, get_settings

_bearer = HTTPBearer(auto_error=False)


class CurrentUser(BaseModel):
    id: int
    email: str | None = None
    role: str


@lru_cache(maxsize=8)
def _load_key(path: str) -> str:
    return Path(path).read_text(encoding="ascii")


def settings_dep(request: Request) -> Settings:
    return getattr(request.app.state, "settings", None) or get_settings()


def get_current_user(credentials: HTTPAuthorizationCredentials | None = Depends(_bearer),
                     settings: Settings = Depends(settings_dep)) -> CurrentUser:
    """Valide le JWT émis par le user-service (signature RS256 avec la clé PUBLIQUE, expiration, émetteur)."""
    if credentials is None:
        raise HTTPException(status_code=401, detail="Authentification requise")
    try:
        claims = jwt.decode(credentials.credentials, _load_key(settings.jwt_public_key_path), algorithms=["RS256"],
                            issuer=settings.jwt_issuer, options={"require": ["exp", "sub", "iss"]})
        return CurrentUser(id=int(claims["sub"]), email=claims.get("email"), role=str(claims.get("role", "")))
    except (jwt.PyJWTError, ValueError, OSError):
        raise HTTPException(status_code=401, detail="Jeton invalide ou expiré") from None


def require_roles(*roles: str):
    def dependency(user: CurrentUser = Depends(get_current_user)) -> CurrentUser:
        if user.role not in roles:
            raise HTTPException(status_code=403, detail="Vous n'avez pas les droits nécessaires pour cette opération")
        return user

    return dependency
