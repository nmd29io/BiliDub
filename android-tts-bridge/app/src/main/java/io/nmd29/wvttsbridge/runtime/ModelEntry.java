package io.nmd29.wvttsbridge.runtime;

import java.util.Locale;

/** Immutable UI snapshot; installed and selected are independent of residency. */
public final class ModelEntry {
    public final String id, title, detail;
    public final long bytes;
    public final boolean installed, selected;
    public ModelEntry(String id,String title,String detail,long bytes,boolean installed,boolean selected){
        this.id=id;this.title=title;this.detail=detail;this.bytes=bytes;this.installed=installed;this.selected=selected;
    }
    public String summary(){
        return detail+(detail.isEmpty()?"":" · ")+(bytes>0?String.format(Locale.ROOT,"%.1f MiB · ",bytes/1048576d):"")
            +(installed?"Đã cài":"Chưa cài")+(selected?" · Đang chọn":"");
    }
    public boolean matches(String query,boolean installedOnly){
        return (!installedOnly||installed)&&(title+" "+detail+" "+id).toLowerCase(Locale.ROOT).contains(query.trim().toLowerCase(Locale.ROOT));
    }
}
