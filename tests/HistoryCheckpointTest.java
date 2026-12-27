package io.nmd29.wvttsbridge.history_storage;
public class HistoryCheckpointTest {
    private static void check(boolean value){if(!value)throw new AssertionError();}
    public static void main(String[] args){
        HistoryCheckpoint c=new HistoryCheckpoint();
        check(!c.due(0,0,true,false));
        check(c.due(1,1000,true,false));
        check(!c.due(3,3000,true,false));
        check(!c.due(3,4000,false,false)); // buffering is not pause
        check(c.due(31,31000,true,false));
        check(c.due(32,32000,false,true));
        check(!c.due(32,33000,false,true));
        check(!c.due(33,34000,true,false));
        check(c.due(34,35000,false,true));
        check(!c.due(Double.NaN,70000,true,false));
        check(c.due(2,70000,true,false)); // seek backwards still records
        System.out.println("PASS history sample cadence, pause and buffering");
    }
}
