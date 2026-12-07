"""O'zbek tili to'plami: qoidalar, namuna suhbatlar va tez-tez uchraydigan xatolarni tuzatish.

Fayllar server/data/ ichida oddiy matn: ularni o'zingiz tahrirlab, yangi namunalar qo'shishingiz mumkin
(server qayta ishga tushganda o'qiladi). Kichik mahalliy model uchun bu yordam beradi, lekin uni
o'zbek tilida mukammal gapiradigan qilib qo'ymaydi.
"""
import re
from dataclasses import dataclass, field
from pathlib import Path

from app.brain.providers import ChatTurn

DATA_DIR = Path(__file__).resolve().parents[2] / "data"
_PAIR = re.compile(r'^-\s*"(.+?)"\s*→\s*"(.+?)"\s*$')


@dataclass
class UzbekPack:
    rules: str = ""
    examples: list[ChatTurn] = field(default_factory=list)
    corrections: list[tuple[str, str]] = field(default_factory=list)

    def fix(self, text: str) -> str:
        for wrong, right in self.corrections:
            text = re.sub(re.escape(wrong), right, text, flags=re.IGNORECASE)
        return text


def parse_examples(raw: str) -> list[ChatTurn]:
    turns: list[ChatTurn] = []
    for line in raw.splitlines():
        line = line.strip()
        if line.startswith("S:"):
            turns.append(ChatTurn("user", line[2:].strip()))
        elif line.startswith("J:") and turns and turns[-1].role == "user":
            turns.append(ChatTurn("assistant", line[2:].strip()))
    if turns and turns[-1].role == "user":
        turns.pop()
    return turns


def load(data_dir: Path = DATA_DIR) -> UzbekPack:
    rules_file, examples_file = data_dir / "uz_til.md", data_dir / "uz_namunalar.txt"
    rules = rules_file.read_text(encoding="utf-8").strip() if rules_file.exists() else ""
    corrections = [m.groups() for line in rules.splitlines() if (m := _PAIR.match(line.strip()))]
    examples = parse_examples(examples_file.read_text(encoding="utf-8")) if examples_file.exists() else []
    return UzbekPack(rules=rules, examples=examples, corrections=corrections)
