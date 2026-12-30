package io.nmd29.wvttsbridge.player_ui;
final class TranscriptOffsetTest {
    private static void check(boolean ok,String message){if(!ok)throw new AssertionError(message);}
    public static void main(String[] args){
        int[] rows={0,1,-1,2,3};
        check(PlayerUiState.activeCueOffset(2,rows.length,2,false,i->rows[i])==3,"transient ASR marker shifts active cue");
        check(PlayerUiState.activeCueOffset(0,rows.length,2,false,i->rows[i])==0,"preceding cue unchanged");
        int[] filtered={1,3,7};
        check(PlayerUiState.activeCueOffset(3,filtered.length,-1,true,i->filtered[i])==1,"filtered original indices");
        check(PlayerUiState.activeCueOffset(2,filtered.length,-1,true,i->filtered[i])==-1,"absent filtered cue");
        check(PlayerUiState.activeCueOffset(0,0,-1,false,i->0)==-1,"empty list");
        check(PlayerUiState.activeCueOffset(-1,rows.length,2,false,i->rows[i])==-1,"no active cue");
        check(PlayerUiState.asrOffset(-1,2)==-1&&PlayerUiState.asrOffset(2,2)==3,"silent-gap cue and marker");
        System.out.println("PASS transcript original-index projection and ASR marker offsets");
    }
}
