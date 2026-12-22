package in.bilalsalmani.photoorbit;
import android.content.*;
import android.net.Uri;
import android.security.keystore.*;
import java.io.*;
import java.security.*;
import java.util.*;
import javax.crypto.*;
import javax.crypto.spec.GCMParameterSpec;

final class Vault {
    final Context c;final File root;
    Vault(Context c){this.c=c.getApplicationContext();root=new File(c.getFilesDir(),"vault");root.mkdirs();}
    private Key key()throws Exception{
        KeyStore ks=KeyStore.getInstance("AndroidKeyStore");ks.load(null);
        if(!ks.containsAlias("photo_orbit_aes")){
            KeyGenerator kg=KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES,"AndroidKeyStore");
            kg.init(new KeyGenParameterSpec.Builder("photo_orbit_aes",KeyProperties.PURPOSE_ENCRYPT|KeyProperties.PURPOSE_DECRYPT).setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).setKeySize(256).build());kg.generateKey();
        }return ks.getKey("photo_orbit_aes",null);
    }
    File add(PhotoIndex.Item p)throws Exception{
        File f=new File(root,UUID.randomUUID()+".vault");Cipher ci=Cipher.getInstance("AES/GCM/NoPadding");ci.init(Cipher.ENCRYPT_MODE,key());
        try(FileOutputStream raw=new FileOutputStream(f);InputStream in=c.getContentResolver().openInputStream(p.uri)){
            if(in==null)throw new IOException("Cannot read original");byte[] iv=ci.getIV();raw.write(iv.length);raw.write(iv);
            try(DataOutputStream out=new DataOutputStream(new CipherOutputStream(raw,ci))){out.writeUTF(p.name);out.writeUTF(p.mime);byte[] buffer=new byte[65536];int n;while((n=in.read(buffer))!=-1)out.write(buffer,0,n);}
        }catch(Exception e){f.delete();throw e;}return f;
    }
    File[] list(){File[] f=root.listFiles((d,n)->n.endsWith(".vault"));if(f==null)return new File[0];Arrays.sort(f,(a,b)->Long.compare(b.lastModified(),a.lastModified()));return f;}
    DataInputStream open(File f)throws Exception{
        FileInputStream raw=new FileInputStream(f);try{int n=raw.read();if(n!=12)throw new IOException("Invalid vault file");byte[] iv=new byte[n];new DataInputStream(raw).readFully(iv);Cipher ci=Cipher.getInstance("AES/GCM/NoPadding");ci.init(Cipher.DECRYPT_MODE,key(),new GCMParameterSpec(128,iv));return new DataInputStream(new CipherInputStream(raw,ci));}catch(Exception e){raw.close();throw e;}
    }
    String name(File f)throws Exception{try(DataInputStream in=open(f)){return in.readUTF();}}
}
