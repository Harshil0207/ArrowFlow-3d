import java.io.*;
import java.nio.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.security.cert.CertificateFactory;
import java.util.*;
import java.util.jar.*;

class VerifyBundle {
    static void check(boolean ok, String why) {
        if (!ok) throw new IllegalStateException(why);
    }
    static void elf(byte[] data,String name) {
        ByteBuffer b=ByteBuffer.wrap(data).order(ByteOrder.LITTLE_ENDIAN);
        boolean x64=b.get(4)==2;
        check(x64 == name.contains("64"),name+" ABI mismatch");
        int start=x64 ? Math.toIntExact(b.getLong(32)) : b.getInt(28);
        int step=Short.toUnsignedInt(b.getShort(x64?54:42));
        int count=Short.toUnsignedInt(b.getShort(x64?56:44));
        int loads=0;
        for(int i=0;i<count;i++){
            int off=start+i*step;
            if(b.getInt(off)!=1) continue;
            loads++;
            long align=x64?b.getLong(off+48):b.getInt(off+28);
            if(x64) check(align>=16384,name+" alignment "+align);
        }
        check(loads>0,name+" missing load segments");
    }
    public static void main(String[] args) throws Exception {
        try(var stream=Files.newInputStream(Path.of(args[1]));var jar=new JarFile(args[0],true)){
            var expected=CertificateFactory.getInstance("X.509").generateCertificate(stream);
            var libs=new TreeMap<String,Set<String>>();
            int verified=0;
            boolean campaign=false;
            for(var entry:Collections.list(jar.entries())){
                String path=entry.getName();
                if(entry.isDirectory() || path.matches("(?i)META-INF/[^/]+\\.(SF|RSA|EC|DSA|MF)")) continue;
                byte[] bytes;
                try(var in=jar.getInputStream(entry)){bytes=in.readAllBytes();}
                check(entry.getCertificates()!=null && Arrays.asList(entry.getCertificates()).contains(expected),"Wrong signer: "+path);
                verified++;
                check(!path.matches("(?i).*\\.(jks|p12|keystore|dpapi|af1|pem|key)$"),path);
                if(path.endsWith("/arrowflow/campaign.af")) {
                    check(new String(bytes,StandardCharsets.UTF_8).lines().filter(s->s.matches("[0-9]+\\|.*")).count()==100,"Campaign incomplete");
                    campaign=true;
                }
                if(path.endsWith(".dex")){
                    var dex=new String(bytes,StandardCharsets.ISO_8859_1);
                    for(String token:List.of("InspectionActivity;","CampaignInspectorKt;","SampleLevels;","DeviceTest;","ArrowMetric","androidx/test/runner/AndroidJUnitRunner;"))
                        check(!dex.contains(token),"Development content: "+token);
                }
                if(path.endsWith(".so") && path.startsWith("base/lib/")){
                    elf(bytes,path);
                    libs.computeIfAbsent(path.split("/")[2],k->new TreeSet<>()).add(path.split("/")[3]);
                }
            }
            check(campaign && verified>0,"No campaign or signed entries");
            check(libs.containsKey("arm64-v8a") && libs.containsKey("x86_64"),"Missing 64-bit ABI");
            check(libs.get("arm64-v8a").containsAll(libs.getOrDefault("armeabi-v7a",Set.of())),"ARM parity");
            check(libs.get("x86_64").containsAll(libs.getOrDefault("x86",Set.of())),"Intel parity");
            System.out.println(verified+" signed entries. 64-bit 16 KB ELF checks passed. "+libs);
        }
    }
}
