package io.nmd29.wvttsbridge.player_ui;

/** List adapter positions map to stable logical video indices, independent of presentation. */
public enum VideoLayout {
    LIST(1), LARGE(1), GRID(2);
    public final int columns;
    VideoLayout(int columns){this.columns=columns;}
    public int rows(int count){return (Math.max(0,count)+columns-1)/columns;}
    public int item(int row){return Math.max(0,row)*columns;}
    public int row(int item){return Math.max(0,item)/columns;}
    public static VideoLayout parse(String value){try{return valueOf(value);}catch(Exception e){return LIST;}}
}
