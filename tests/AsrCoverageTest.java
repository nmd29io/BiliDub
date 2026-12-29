package io.nmd29.wvttsbridge.subtitle_asr;
import java.util.Arrays;
import java.util.Collections;
public final class AsrCoverageTest {
    static void check(int actual,int expected){if(actual!=expected)throw new AssertionError(actual+" != "+expected);}
    public static void main(String[] args){
        check(AsrCoverage.percent(Collections.emptyList(),100),0);
        check(AsrCoverage.percent(Arrays.asList(new double[]{0,30},new double[]{20,50},new double[]{80,90}),100),60);
        check(AsrCoverage.percent(Arrays.asList(new double[]{50,100},new double[]{0,50}),100),100);
        check(AsrCoverage.percent(Arrays.asList(new double[]{0,99.9}),100),99);
        check(AsrCoverage.percent(Arrays.asList(new double[]{-1,5},new double[]{0,101},new double[]{Double.NaN,5}),100),0);
        check(AsrCoverage.percent(Collections.emptyList(),0),-1);
        System.out.println("PASS ASR cached-window duration coverage");
    }
}
