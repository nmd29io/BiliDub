package io.nmd29.wvttsbridge;

import java.util.ArrayDeque;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

final class BridgeLog {
    private static final int LIMIT=80;
    private static final ArrayDeque<String> rows=new ArrayDeque<>();
    private static final SimpleDateFormat format=new SimpleDateFormat("HH:mm:ss",Locale.ROOT);
    static synchronized void add(String message){
        if(message==null)return;
        String value=message.replaceAll("[\\r\\n]+"," ").replaceAll("(?i)https?://\\S+","[URL]").replaceAll("(?i)\\b[a-f0-9]{64}\\b","[token]");
        if(value.length()>200)value=value.substring(0,200);
        if(rows.size()==LIMIT)rows.removeFirst();
        rows.addLast(format.format(new Date())+"  "+value);
    }
    static synchronized String snapshot(){return String.join("\n",rows);}
    static synchronized void clear(){rows.clear();}
}
