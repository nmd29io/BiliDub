package io.nmd29.wvttsbridge.player_ui;
/** One side and one burst; successful relative seek notifications are counted together. */
final class SeekFeedback {
    private int total;
    private long last;
    int add(int delta,long now){if(delta==0)return total;if(total==0||Integer.signum(total)!=Integer.signum(delta)||now-last>900)total=delta;else total+=delta;last=now;return total;}
    void reset(){total=0;last=0;}
    static int delta(String message){
        if(message==null||!message.matches("[+-][0-9]+ giây"))return 0;
        try{return Integer.parseInt(message.substring(0,message.indexOf(' ')));}catch(NumberFormatException e){return 0;}
    }
}
