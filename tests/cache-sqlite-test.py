"""Check the actual cache schema and combined LRU/stat SQL against file-backed SQLite."""
import sqlite3, re, pathlib, tempfile
s=(pathlib.Path(__file__).resolve().parent.parent / 'android-tts-bridge/app/src/main/java/io/nmd29/wvttsbridge/history_storage/DiskCache.java').read_text()
sql=re.findall(r'db\.execSQL\("((?:CREATE TABLE|CREATE INDEX)[^"]+)"\)',s)
with tempfile.TemporaryDirectory() as d:
    path=d+'/cache.db'
    db=sqlite3.connect(path)
    for q in sql:
        if 'cue_items' not in q and 'cue_item_lru' not in q and 'cue_media' not in q: db.execute(q)
    db.execute("PRAGMA user_version=1")
    db.execute("INSERT INTO cues VALUES ('legacy',0,'Xin chào',130,1)")
    db.execute("INSERT INTO cues VALUES ('other',0,'Keep me',120,2)")
    db.commit();db.close()
    db=sqlite3.connect(path)
    for q in sql:
        if 'cue_items' in q or 'cue_item_lru' in q: db.execute(q)
    db.execute("PRAGMA user_version=2")
    for idx,text in db.execute("SELECT idx,text FROM cues WHERE scope=?",('legacy',)).fetchall():
        db.execute("INSERT OR REPLACE INTO cue_items VALUES (?,?,?,?,?)",('stable','key-'+str(idx),text,188,3))
    db.execute("DELETE FROM cues WHERE scope=? AND idx>=0 AND idx<?",('legacy','1'))
    db.commit();db.close()
    db=sqlite3.connect(path)
    assert db.execute("SELECT text FROM cue_items WHERE scope=? AND cue_key=?",('stable','key-0')).fetchone()[0]=='Xin chào'
    assert db.execute("SELECT text FROM cues WHERE scope='other'").fetchone()[0]=='Keep me'
    assert db.execute("SELECT COALESCE(SUM(size),0) FROM (SELECT size FROM cues UNION ALL SELECT size FROM cue_items)").fetchone()[0]==308
    assert db.execute("SELECT (SELECT COUNT(*) FROM cues)+(SELECT COUNT(*) FROM cue_items)").fetchone()[0]==2
    rows=db.execute("SELECT kind,rid,size FROM (SELECT 0 AS kind,rowid AS rid,size,touched FROM cues UNION ALL SELECT 1 AS kind,rowid AS rid,size,touched FROM cue_items) ORDER BY touched,kind,rid LIMIT 256").fetchall()
    assert rows[0][0]==0
    for q in sql:
        if 'cue_media' in q: db.execute(q)
    db.execute("PRAGMA user_version=3")
    db.execute("INSERT INTO cue_media VALUES ('/video/BVtest/?p=1','42','stable',0)")
    badge="SELECT DISTINCT m.asr FROM cue_media m WHERE m.route=? AND (?='' OR m.cid=?) AND EXISTS (SELECT 1 FROM cue_items i WHERE i.scope=m.scope)"
    assert db.execute(badge,('/video/BVtest/?p=1','42','42')).fetchone()==(0,)
    assert db.execute(badge,('/video/BVtest/?p=1','43','43')).fetchone() is None
    db.execute("DELETE FROM cue_items WHERE scope='stable'")
    assert db.execute(badge,('/video/BVtest/?p=1','42','42')).fetchone() is None
    db.close()
print('PASS SQLite v1 -> v2 -> v3, migration, persistence, stats, LRU and cache-backed badges')
