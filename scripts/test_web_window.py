"""Exercise the exact web query against a throwaway database, never user messages."""
from pathlib import Path
import sqlite3

root = Path(__file__).resolve().parents[1]
source = (root / 'core/chat/src/main/kotlin/com/meyouww/core/chat/ChatDatabase.kt').read_text(encoding='utf-8')
query = source.split('fun observeWebWindow(')[0].split('"""')[-2]
db = sqlite3.connect(':memory:')
db.execute("""CREATE TABLE messages (
 id TEXT PRIMARY KEY, conversationId TEXT, seq INTEGER, sentAt INTEGER, kind TEXT, deleted INTEGER,
 fromMe INTEGER, text TEXT, status TEXT, saved INTEGER, starred INTEGER, senderId TEXT, editedAt INTEGER,
 sticker TEXT, attachment TEXT, extra TEXT)""")
for n in range(1, 251):
    db.execute("INSERT INTO messages VALUES(?, 'a', ?, ?, 'text', 0, 0, '', '', ?, ?, '', NULL, NULL, 'secret', 'secret')",
               (str(n), n, n, n in (1, 2, 249), n in (2, 3, 249)))
db.execute("UPDATE messages SET deleted=1, starred=1 WHERE id='250'")
db.execute("UPDATE messages SET kind='hidden_art', saved=1 WHERE id='248'")
db.execute("UPDATE messages SET conversationId='b', starred=1 WHERE id='247'")
db.execute("UPDATE messages SET seq=NULL WHERE id='20'")

def ids(chat):
    rows = db.execute(query, {'conversationId': chat})
    assert not {'attachment', 'extra', 'receipts'}.intersection(col[0] for col in rows.description)
    return [int(row[0]) for row in rows]

def ink(chat):
    return {row[0]: row[-1] for row in db.execute(query, {'conversationId': chat}) if row[-1] is not None}

assert ink('a') == {}
db.execute("UPDATE messages SET kind='chat_art' WHERE id='246'")
assert ink('a') == {'246': 'secret'}
assert ids('a') == [1, 2, 3] + list(range(149, 247)) + [249, 20]
assert ids('b') == [247] and ids('empty') == []
db.execute("UPDATE messages SET starred=0,saved=0 WHERE id IN ('1','2','3')")
assert len(ids('a')) == 100 and ids('a')[0] == 149
db.execute("DELETE FROM messages WHERE id = '149'")
assert ids('a')[0] == 148
print('Room window passed for 250 rows, overlapping pins, hidden/deleted rows, pending send, unpin and chat isolation')
