package io.nmd29.wvttsbridge.narration;
final class ViSpeechTest {
    static void check(String raw,String expected){
        String actual=ViSpeech.normalize(raw);
        if(!expected.equals(actual))throw new AssertionError(raw+" => "+actual);
    }
    public static void main(String[] args){
        check("27/12/2026 08:05","ngày 27 tháng 12 năm 2026 8 giờ 5 phút");
        check("2024-02-29 23:59:01","ngày 29 tháng 2 năm 2024 23 giờ 59 phút 1 giây");
        check("ngày 01/01/2025","ngày 1 tháng 1 năm 2025");
        check("29/02/2025 24:61","29/02/2025 24:61");
        check("8h30 và 12:00","8 giờ 30 phút và 12 giờ");
        check("AI: 12,05%","ây ai: 12 phẩy 0 5 phần trăm");
        check("https://x.com/12/02/2025 0.12.69","https://x.com/12/02/2025 0.12.69");
        check("1.500.000đ","1.500.000đ");
        check("Hello, Việt Nam!","Hello, Việt Nam!");
        System.out.println("PASS Vietnamese dates, times, decimals, abbreviations, URLs and invalid inputs");
    }
}
