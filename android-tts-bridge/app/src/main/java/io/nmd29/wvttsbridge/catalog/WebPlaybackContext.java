package io.nmd29.wvttsbridge.catalog;

import java.net.URI;
import java.util.Locale;
import java.util.Map;

/** Public discovery context, never credentials or a browser impersonation profile.
 * Only the actual document origin is forwarded; paths, query parameters and fragments
 * must not accompany media requests (including redirects and manifest children).
 */
final class WebPlaybackContext {
    private WebPlaybackContext(){}
    static String origin(String raw){
        if(raw==null||raw.length()>4096||raw.indexOf('\r')>=0||raw.indexOf('\n')>=0)return "";
        try{
            URI u=new URI(raw);
            String host=u.getHost();
            if(!"https".equalsIgnoreCase(u.getScheme())||host==null||u.getUserInfo()!=null||u.getPort()!=-1&&u.getPort()!=443)return "";
            host=host.toLowerCase(Locale.ROOT);
            if(!host.contains(".")||host.endsWith(".")||host.endsWith(".local")||host.endsWith(".localhost")||host.matches("[0-9.]+")||host.contains(":"))return "";
            return "https://"+host+"/";
        }catch(Exception ignored){return "";}
    }
    // Since MPV sends a single referrer to manifest children/redirects, use no
    // referrer for same-origin-only policies instead of widening their scope.
    private static boolean forbids(String policy){
        if(policy==null)return false;
        for(String token:policy.split(",")){
            token=token.trim().toLowerCase(Locale.ROOT);
            if(token.equals("no-referrer")||token.equals("same-origin")||token.equals("never"))return true;
        }
        return false;
    }
    static String document(String document,String... policies){
        for(String policy:policies)if(forbids(policy))return "";
        return origin(document);
    }
    static String observed(Map<String,String> headers){
        if(headers==null)return "";
        String referer="";
        boolean seen=false;
        for(Map.Entry<String,String> h:headers.entrySet())if("referer".equalsIgnoreCase(h.getKey())){
            if(seen)return ""; // Ambiguous request: do not synthesize a header.
            seen=true;referer=origin(h.getValue());
        }
        return referer;
    }
    static String checked(String value){
        if(value==null||value.isEmpty())return "";
        if(!value.equals(origin(value)))throw new IllegalArgumentException("Invalid web referrer");
        return value;
    }
}
