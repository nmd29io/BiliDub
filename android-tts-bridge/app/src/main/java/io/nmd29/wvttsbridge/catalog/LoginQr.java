package io.nmd29.wvttsbridge.catalog;

import java.nio.charset.StandardCharsets;
import java.util.Arrays;

/** Small offline QR Model 2 encoder: byte mode, version 10-L, mask 0.
 * Fixed version bounds the expected login URL and avoids an extra library.
 */
final class LoginQr {
    private static final int N=57,DATA=274,ECC=18;
    private final boolean[][] modules=new boolean[N][N],reserved=new boolean[N][N];
    static boolean[][] encode(String url){
        byte[] text=url.getBytes(StandardCharsets.UTF_8);
        if(text.length==0||text.length>271)throw new IllegalArgumentException("QR quá dài");
        LoginQr qr=new LoginQr();qr.patterns();qr.place(codewords(text));return qr.modules;
    }
    private static final class Bits {
        final byte[] bytes=new byte[DATA];int count;
        void append(int value,int n){for(int i=n-1;i>=0;i--){if(((value>>>i)&1)!=0)bytes[count>>>3]|=1<<(7-(count&7));count++;}}
    }
    static byte[] codewords(byte[] text){
        Bits b=new Bits();b.append(4,4);b.append(text.length,16);
        for(byte x:text)b.append(x&255,8);
        b.append(0,Math.min(4,DATA*8-b.count));b.append(0,(8-b.count%8)%8);
        for(int i=0;b.count<DATA*8;i++)b.append(i%2==0?236:17,8);
        int[] lens={68,68,69,69};byte[][] parts=new byte[4][],ecc=new byte[4][];
        byte[] poly=divisor();int at=0;
        for(int i=0;i<4;i++){parts[i]=Arrays.copyOfRange(b.bytes,at,at+lens[i]);at+=lens[i];ecc[i]=remainder(parts[i],poly);}
        byte[] out=new byte[346];int k=0;
        for(int col=0;col<69;col++)for(int i=0;i<4;i++)if(col<parts[i].length)out[k++]=parts[i][col];
        for(int col=0;col<ECC;col++)for(int i=0;i<4;i++)out[k++]=ecc[i][col];
        return out;
    }
    private static int mul(int x,int y){
        int z=0;for(int i=7;i>=0;i--){z=(z<<1)^((z>>>7)*0x11d);z^=((y>>>i)&1)*x;}return z;
    }
    private static byte[] divisor(){
        byte[] p=new byte[ECC];p[ECC-1]=1;int root=1;
        for(int i=0;i<ECC;i++){
            for(int j=0;j<ECC;j++){p[j]=(byte)mul(p[j]&255,root);if(j+1<ECC)p[j]^=p[j+1];}
            root=mul(root,2);
        }
        return p;
    }
    private static byte[] remainder(byte[] data,byte[] p){
        byte[] rem=new byte[ECC];for(byte x:data){int factor=(x^rem[0])&255;System.arraycopy(rem,1,rem,0,ECC-1);rem[ECC-1]=0;
            for(int i=0;i<ECC;i++)rem[i]^=(byte)mul(p[i]&255,factor);}
        return rem;
    }
    private void set(int x,int y,boolean black){if(x>=0&&x<N&&y>=0&&y<N){modules[y][x]=black;reserved[y][x]=true;}}
    private void finder(int cx,int cy){for(int y=-4;y<=4;y++)for(int x=-4;x<=4;x++){int d=Math.max(Math.abs(x),Math.abs(y));set(cx+x,cy+y,d!=2&&d!=4);}}
    private void alignment(int cx,int cy){for(int y=-2;y<=2;y++)for(int x=-2;x<=2;x++)set(cx+x,cy+y,Math.max(Math.abs(x),Math.abs(y))!=1);}
    private static boolean bit(int v,int i){return (v>>>i&1)!=0;}
    private void patterns(){
        for(int i=0;i<N;i++){set(6,i,i%2==0);set(i,6,i%2==0);}
        finder(3,3);finder(N-4,3);finder(3,N-4);
        int[] centers={6,28,50};
        for(int y:centers)for(int x:centers)if(!(x==6&&y==6||x==50&&y==6||x==6&&y==50))alignment(x,y);
        int format=8,rem=format;
        for(int i=0;i<10;i++)rem=(rem<<1)^((rem>>>9)*0x537);
        int bits=((format<<10)|rem)^0x5412;
        for(int i=0;i<=5;i++)set(8,i,bit(bits,i));
        set(8,7,bit(bits,6));set(8,8,bit(bits,7));set(7,8,bit(bits,8));
        for(int i=9;i<15;i++)set(14-i,8,bit(bits,i));
        for(int i=0;i<8;i++)set(N-1-i,8,bit(bits,i));
        for(int i=8;i<15;i++)set(8,N-15+i,bit(bits,i));
        set(8,N-8,true);
        rem=10;for(int i=0;i<12;i++)rem=(rem<<1)^((rem>>>11)*0x1f25);
        bits=(10<<12)|rem;
        for(int i=0;i<18;i++){int a=N-11+i%3,b=i/3;set(a,b,bit(bits,i));set(b,a,bit(bits,i));}
    }
    private void place(byte[] data){
        int k=0;for(int right=N-1;right>=1;right-=2){if(right==6)right=5;
            for(int i=0;i<N;i++){int y=((right+1)&2)==0?N-1-i:i;
                for(int j=0;j<2;j++){int x=right-j;if(reserved[y][x])continue;
                    boolean v=k<data.length*8&&bit(data[k>>>3]&255,7-(k&7));k++;
                    modules[y][x]=v^((x+y)%2==0);
                }
            }
        }
        if(k!=data.length*8)throw new IllegalStateException("QR layout");
    }
}
