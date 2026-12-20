package io.nmd29.wvttsbridge;

/** List adapter positions map to stable logical video indices, independent of presentation. */
enum VideoLayout {
    LIST(1), LARGE(1), GRID(2);
    final int columns;
    VideoLayout(int columns){this.columns=columns;}
    int rows(int count){return (Math.max(0,count)+columns-1)/columns;}
    int item(int row){return Math.max(0,row)*columns;}
    int row(int item){return Math.max(0,item)/columns;}
    static VideoLayout parse(String value){try{return valueOf(value);}catch(Exception e){return LIST;}}
}
