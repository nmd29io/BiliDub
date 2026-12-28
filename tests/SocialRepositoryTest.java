package io.nmd29.wvttsbridge.catalog;

public final class SocialRepositoryTest {
    private static void check(boolean b){if(!b)throw new AssertionError();}
    public static void main(String[] args){
        String a=SocialRepository.key("bili","u1","post","1");
        String b=SocialRepository.key("bili","u2","post","1");
        String c=SocialRepository.key("x","u1","post","1");
        String d=SocialRepository.key("bili","u1","author","1");
        check(SocialRepository.get(a)==null);
        check(SocialRepository.begin(a,false));
        check(SocialRepository.pending(a));
        check(!SocialRepository.begin(a,true));
        SocialRepository.finish(a,Boolean.TRUE);
        check(Boolean.TRUE.equals(SocialRepository.get(a)));
        check(!SocialRepository.begin(a,false));
        check(SocialRepository.begin(a,true));
        SocialRepository.finish(a,null);
        check(Boolean.TRUE.equals(SocialRepository.get(a)));
        check(!SocialRepository.begin(a,false));
        check(SocialRepository.get(b)==null&&SocialRepository.get(c)==null&&SocialRepository.get(d)==null);
        check(SocialRepository.begin(a,true));
        check(Boolean.TRUE.equals(SocialRepository.get(a)));
        SocialRepository.finish(a,Boolean.FALSE);
        for(int i=0;i<520;i++){
            String k=SocialRepository.key("x","u1","post",""+(i+100));
            check(SocialRepository.begin(k,false));SocialRepository.finish(k,i);
        }
        check(SocialRepository.get(a)==null);
        System.out.println("PASS social cache scope, single flight, refresh retention and eviction");
    }
}
