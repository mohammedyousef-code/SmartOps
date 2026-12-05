import re
import unicodedata

_STOPWORDS = frozenset(
    "le la les un une des de du et ou en au aux a ai as ont est sont ce cet cette ces se sa son ses mon ma mes ton "
    "ta tes notre nos votre vos leur leurs que qui quoi dont par pour sur sous dans avec sans il elle ils elles on "
    "je tu nous vous ne pas plus ni mais donc car si y l d j n s t c m qu "
    "the a an of to in on at for and or is are was were be been it this that with from by as not no".split()
)


def strip_accents(text: str) -> str:
    return "".join(c for c in unicodedata.normalize("NFKD", text) if not unicodedata.combining(c))


def normalize(text: str) -> str:
    """Minuscules, sans accents, ponctuation remplacée par des espaces."""
    lowered = strip_accents(text).lower()
    return re.sub(r"[^a-z0-9]+", " ", lowered).strip()


def tokens(text: str) -> list[str]:
    """Mots significatifs (sans mots vides)."""
    return [t for t in normalize(text).split() if len(t) >= 2 and t not in _STOPWORDS]
