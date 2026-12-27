package io.nmd29.wvttsbridge.history_storage;
final class CoverPathTest {
    public static void main(String[] args){
        check("/bfs/a.jpg@480w_75q.webp",CoverPath.thumbnail("/bfs/a.jpg"));
        check("/bfs/a.PNG@480w_75q.webp",CoverPath.thumbnail("/bfs/a.PNG"));
        check("/bfs/a.jpg@320w.webp",CoverPath.thumbnail("/bfs/a.jpg@320w.webp"));
        check("/bfs/a.gif",CoverPath.thumbnail("/bfs/a.gif"));
        check("/bfs/a.jpg@480w_75q.webp",CoverPath.thumbnail(CoverPath.thumbnail("/bfs/a.jpg")));
        System.out.println("PASS thumbnail variant path and already-transformed fallback");
    }
    private static void check(String a,String b){if(!a.equals(b))throw new AssertionError(b);}
}
