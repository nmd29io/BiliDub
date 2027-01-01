package io.nmd29.wvttsbridge.player_ui;

/** List adapter positions map to stable logical video indices, independent of presentation. */
public enum VideoLayout {
    LIST(1), LARGE(1), GRID(2);
    public final int columns;
    VideoLayout(int columns){this.columns=columns;}
    public int rows(int count){return (Math.max(0,count)+columns-1)/columns;}
    public int item(int row){return Math.max(0,row)*columns;}
    public int row(int item){return Math.max(0,item)/columns;}
    /** Width stays fixed by the chosen layout; only image height follows its intrinsic aspect. */
    public static int thumbnailHeight(int width,int imageWidth,int imageHeight){
        int w=Math.max(1,width);
        long h=imageWidth>0&&imageHeight>0?Math.round(w*(double)imageHeight/imageWidth):w*9L/16;
        return (int)Math.max(1,Math.min(0x00ffffffL,h));
    }
    public static boolean portraitThumbnail(int width,int height){return width>0&&height>width;}
    public static VideoLayout parse(String value){try{return valueOf(value);}catch(Exception e){return LIST;}}
}
