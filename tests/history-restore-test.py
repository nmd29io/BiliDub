"""Exercise SQLite scope/timestamp tombstone predicates from HistoryRepository, not device UI."""
import pathlib, re, sqlite3
src = (pathlib.Path(__file__).resolve().parents[1]/"android-tts-bridge/app/src/main/java/io/nmd29/wvttsbridge/history_storage/HistoryRepository.java").read_text()
delete_where = re.search(r'db.delete\("hidden","(scope=\? AND at<\?)"',src).group(1)
hidden_query = re.search(r'rawQuery\("(SELECT max\(at\) FROM hidden WHERE [^"]+)"',src).group(1)
db = sqlite3.connect(":memory:")
db.execute("CREATE TABLE hidden(scope TEXT,url TEXT,at INTEGER,PRIMARY KEY(scope,url))")
db.executemany("INSERT INTO hidden VALUES (?,?,?)",[("uid:1","*",100),("uid:1","later",250),("uid:2","*",100),("local","*",100)])
def hidden(scope,url,remote_at):
    at=db.execute(hidden_query,(scope,url)).fetchone()[0]
    return at is not None and at>=remote_at
assert hidden("uid:1","old",50) # automatic sync cannot resurrect a deleted item
db.execute("DELETE FROM hidden WHERE "+delete_where,("uid:1",200))
assert not hidden("uid:1","old",50)
assert hidden("uid:1","later",150) # delete during the request retained
assert hidden("uid:2","old",50)
assert hidden("local","old",50)
assert "restoreBefore>0&&!rows.isEmpty()" in src
print("PASS explicit history restoration, concurrent delete and account/device isolation")
