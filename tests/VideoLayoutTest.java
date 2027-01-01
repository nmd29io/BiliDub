package io.nmd29.wvttsbridge.player_ui;
final class VideoLayoutTest {
    public static void main(String[] args){
        check(VideoLayout.parse("invalid")==VideoLayout.LIST);
        check(VideoLayout.parse("GRID")==VideoLayout.GRID);
        check(VideoLayout.LIST.rows(5)==5&&VideoLayout.LARGE.rows(5)==5);
        check(VideoLayout.GRID.rows(0)==0&&VideoLayout.GRID.rows(1)==1&&VideoLayout.GRID.rows(5)==3);
        check(VideoLayout.GRID.item(2)==4&&VideoLayout.GRID.row(5)==2);
        for(VideoLayout m:VideoLayout.values())for(int count=1;count<50;count++)for(int i=0;i<count;i++){
            int row=m.row(i);check(row<m.rows(count)&&m.item(row)<=i&&i<m.item(row)+m.columns);
        }
        check(VideoLayout.thumbnailHeight(144,1920,1080)==81);
        check(VideoLayout.thumbnailHeight(144,1080,1920)==256);
        check(VideoLayout.thumbnailHeight(360,1080,1920)==640);
        check(VideoLayout.thumbnailHeight(180,1080,1920)==320);
        check(VideoLayout.thumbnailHeight(180,1920,1080)==101);
        check(VideoLayout.thumbnailHeight(180,1000,1000)==180);
        check(VideoLayout.thumbnailHeight(180,1920,800)==75);
        check(VideoLayout.thumbnailHeight(144,0,0)==81);
        check(VideoLayout.thumbnailHeight(144,-1,-1)==81);
        check(VideoLayout.thumbnailHeight(0,0,0)==1);
        check(VideoLayout.portraitThumbnail(1080,1920)&&!VideoLayout.portraitThumbnail(1920,1080)&&!VideoLayout.portraitThumbnail(1000,1000)&&!VideoLayout.portraitThumbnail(0,1920));
        System.out.println("PASS independent layout defaults, stable logical scroll mapping and intrinsic thumbnail heights");
    }
    static void check(boolean ok){if(!ok)throw new AssertionError();}
}
