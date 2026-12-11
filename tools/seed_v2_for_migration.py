#!/usr/bin/env python3
"""Seeds a version-2 Qraa database with data worth losing, so the upgrade can be checked.

The database is the real one the previous APK created on the device, so its schema and its
Room identity hash are exactly what the old app wrote. This script only adds rows: one story,
one chapter with a saved listening position, one saved word and one translated line.

Usage: seed_v2_for_migration.py <path-to-jy_story.db>
"""
import sqlite3
import sys

STORY_ID = "migrated01"
CHAPTER_ID = "migratedc1"
WORD = "gravel"
LINE = "The gravel had been raked that morning."


def main(path: str) -> int:
    db = sqlite3.connect(path)
    try:
        tables = {row[0] for row in db.execute(
            "SELECT name FROM sqlite_master WHERE type='table'")}
        for needed in ("stories", "chapters", "saved_words", "line_translations"):
            if needed not in tables:
                print(f"missing table {needed}: the database is not a version 2 Qraa database")
                return 1

        db.execute(
            "INSERT OR REPLACE INTO stories (id, title, colorIndex, createdAt, isExpanded) "
            "VALUES (?,?,?,?,?)",
            (STORY_ID, "Migrated Story", 0, 1765000000000, 1),
        )
        db.execute(
            "INSERT OR REPLACE INTO chapters (id, storyId, name, orderIndex, text, audioPath, "
            "isLineMode, syncedTimesJson, lastPositionMs, durationMs, scrollIndex, updatedAt) "
            "VALUES (?,?,?,?,?,?,?,?,?,?,?,?)",
            (
                CHAPTER_ID, STORY_ID, "Chapter Kept", 0,
                "The house stood at the end of a road that nobody used any more. "
                "Its windows were dark.",
                None, 0, None, 42000, 610000, 3, 1765000000000,
            ),
        )
        db.execute(
            "INSERT OR REPLACE INTO saved_words (word, arabicMeaning, englishDefinition, "
            "partOfSpeech, phonetic, exampleSentence, contextSentence, storyTitle, masteryLevel, "
            "savedAt) VALUES (?,?,?,?,?,?,?,?,?,?)",
            (
                WORD, "حَصى", "small stones", "noun", None, None,
                "The gravel had been raked that morning.", "Migrated Story", 1, 1765000000000,
            ),
        )
        db.execute(
            "INSERT OR REPLACE INTO line_translations (sourceText, arabicText, cachedAt) "
            "VALUES (?,?,?)",
            (LINE, "كان الحصى قد مُشِّط في ذلك الصباح.", 1765000000000),
        )
        db.commit()

        counts = {
            "stories": db.execute("SELECT COUNT(*) FROM stories").fetchone()[0],
            "chapters": db.execute("SELECT COUNT(*) FROM chapters").fetchone()[0],
            "saved_words": db.execute("SELECT COUNT(*) FROM saved_words").fetchone()[0],
            "line_translations": db.execute("SELECT COUNT(*) FROM line_translations").fetchone()[0],
        }
        version = db.execute("PRAGMA user_version").fetchone()[0]
        print(f"seeded a version {version} database: {counts}")
        return 0
    finally:
        db.close()


if __name__ == "__main__":
    if len(sys.argv) != 2:
        print(__doc__)
        sys.exit(2)
    sys.exit(main(sys.argv[1]))
