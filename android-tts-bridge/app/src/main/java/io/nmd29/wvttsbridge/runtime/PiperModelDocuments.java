package io.nmd29.wvttsbridge.runtime;

import io.nmd29.wvttsbridge.R;

import android.database.Cursor;
import android.database.MatrixCursor;
import android.os.CancellationSignal;
import android.os.ParcelFileDescriptor;
import android.provider.DocumentsContract;
import android.provider.DocumentsContract.Document;
import android.provider.DocumentsContract.Root;
import android.provider.DocumentsProvider;
import java.io.*;

/** Read-only SAF root exposing only the two original files of each downloaded Piper voice. */
public final class PiperModelDocuments extends DocumentsProvider {
    static final String ROOT_ID="voices",AUTHORITY="io.nmd29.bilidub.piper-models";
    private static final String[] ROOT_COLUMNS={Root.COLUMN_ROOT_ID,Root.COLUMN_DOCUMENT_ID,Root.COLUMN_TITLE,Root.COLUMN_SUMMARY,Root.COLUMN_FLAGS,Root.COLUMN_MIME_TYPES,Root.COLUMN_ICON};
    private static final String[] DOC_COLUMNS={Document.COLUMN_DOCUMENT_ID,Document.COLUMN_DISPLAY_NAME,Document.COLUMN_MIME_TYPE,Document.COLUMN_FLAGS,Document.COLUMN_SIZE,Document.COLUMN_LAST_MODIFIED};
    @Override public boolean onCreate(){return true;}
    static boolean modelId(String id){return id!=null&&id.matches("[a-f0-9]{32}");}
    static boolean fileId(String id){return id!=null&&id.matches("[a-f0-9]{32}/(onnx|json)");}
    public static boolean child(String parent,String id){
        if(ROOT_ID.equals(parent))return modelId(id)||fileId(id);
        return modelId(parent)&&fileId(id)&&id.startsWith(parent+"/");
    }
    @Override public boolean isChildDocument(String parent,String id){return child(parent,id);}
    private static MatrixCursor cursor(String[] projection,String[] defaults){return new MatrixCursor(projection==null?defaults:projection);}
    private static void put(MatrixCursor c,MatrixCursor.RowBuilder row,String name,Object value){if(c.getColumnIndex(name)>=0)row.add(name,value);}
    @Override public Cursor queryRoots(String[] projection){
        MatrixCursor c=cursor(projection,ROOT_COLUMNS);MatrixCursor.RowBuilder r=c.newRow();
        put(c,r,Root.COLUMN_ROOT_ID,ROOT_ID);put(c,r,Root.COLUMN_DOCUMENT_ID,ROOT_ID);
        put(c,r,Root.COLUMN_TITLE,"BiliDub · Model Piper");put(c,r,Root.COLUMN_SUMMARY,"ONNX và JSON đã tải");
        put(c,r,Root.COLUMN_FLAGS,Root.FLAG_SUPPORTS_IS_CHILD);put(c,r,Root.COLUMN_MIME_TYPES,"*/*");
        put(c,r,Root.COLUMN_ICON,android.R.drawable.ic_btn_speak_now);return c;
    }
    private PiperModels.Model model(String id)throws FileNotFoundException{
        if(!modelId(id))throw new FileNotFoundException();
        try{return new PiperModels.Model(new File(PiperModels.root(getContext()),id));}
        catch(Exception e){throw new FileNotFoundException("Model không còn tồn tại");}
    }
    private File file(String id)throws FileNotFoundException{
        if(!fileId(id))throw new FileNotFoundException();
        PiperModels.Model m=model(id.substring(0,32));File f=id.endsWith("/onnx")?m.model:m.config;
        try{File expected=new File(new File(PiperModels.root(getContext()).getCanonicalFile(),m.id),id.endsWith("/onnx")?"voice.onnx":"voice.onnx.json");if(!f.isFile()||!f.getCanonicalFile().equals(expected))throw new FileNotFoundException();}
        catch(IOException e){throw new FileNotFoundException();}
        return f;
    }
    private String safeName(PiperModels.Model m){String n=m.label.replaceAll("[/\\\\:\\p{Cntrl}]","_").trim();return n.isEmpty()?"voice":n;}
    private void add(MatrixCursor c,String id)throws FileNotFoundException{
        String name,mime;long size=0,modified=0;
        if(ROOT_ID.equals(id)){name="Model Piper";mime=Document.MIME_TYPE_DIR;}
        else if(modelId(id)){name=model(id).label;mime=Document.MIME_TYPE_DIR;}
        else{File f=file(id);PiperModels.Model m=model(id.substring(0,32));boolean onnx=id.endsWith("/onnx");name=safeName(m)+(onnx?".onnx":".onnx.json");mime=onnx?"application/octet-stream":"application/json";size=f.length();modified=f.lastModified();}
        MatrixCursor.RowBuilder row=c.newRow();put(c,row,Document.COLUMN_DOCUMENT_ID,id);put(c,row,Document.COLUMN_DISPLAY_NAME,name);put(c,row,Document.COLUMN_MIME_TYPE,mime);
        put(c,row,Document.COLUMN_FLAGS,0);put(c,row,Document.COLUMN_SIZE,size);put(c,row,Document.COLUMN_LAST_MODIFIED,modified);
    }
    @Override public Cursor queryDocument(String id,String[] projection)throws FileNotFoundException{
        MatrixCursor c=cursor(projection,DOC_COLUMNS);add(c,id);return c;
    }
    @Override public Cursor queryChildDocuments(String parent,String[] projection,String sortOrder)throws FileNotFoundException{
        MatrixCursor c=cursor(projection,DOC_COLUMNS);
        if(ROOT_ID.equals(parent)){for(PiperModels.Model m:PiperModels.list(getContext()))try{add(c,m.id);}catch(FileNotFoundException ignored){}}
        else if(modelId(parent)){model(parent);add(c,parent+"/onnx");add(c,parent+"/json");}
        else throw new FileNotFoundException();
        return c;
    }
    @Override public ParcelFileDescriptor openDocument(String id,String mode,CancellationSignal signal)throws FileNotFoundException{
        if(!"r".equals(mode))throw new FileNotFoundException("Chỉ đọc");
        if(signal!=null)signal.throwIfCanceled();return ParcelFileDescriptor.open(file(id),ParcelFileDescriptor.MODE_READ_ONLY);
    }
}
