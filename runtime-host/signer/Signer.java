import java.io.*; import java.nio.file.*; import java.security.*; import java.security.cert.Certificate; import java.util.Base64;
/** Alat bangun (jalan di PC, bukan di aplikasi): tanda tangan plugin + ekspor kunci publik.
 *  Mode sign:  Signer sign <ks.p12> <pass> <manifest> <dex> <out.sig>
 *  Mode pub:   Signer pub  <ks.p12> <pass>  -> mencetak Base64 kunci publik X.509 */
public class Signer {
    public static void main(String[] a) throws Exception {
        KeyStore ks = KeyStore.getInstance("PKCS12");
        try (InputStream in = new FileInputStream(a[1])) { ks.load(in, a[2].toCharArray()); }
        String alias = ks.aliases().nextElement();
        if (a[0].equals("pub")) {
            Certificate c = ks.getCertificate(alias);
            System.out.println(Base64.getEncoder().encodeToString(c.getPublicKey().getEncoded()));
            return;
        }
        PrivateKey pk = (PrivateKey) ks.getKey(alias, a[2].toCharArray());
        Signature s = Signature.getInstance("SHA256withRSA"); s.initSign(pk);
        s.update(Files.readAllBytes(Path.of(a[3]))); s.update(Files.readAllBytes(Path.of(a[4])));
        Files.writeString(Path.of(a[5]), Base64.getEncoder().encodeToString(s.sign()));
        System.out.println("signed -> " + a[5]);
    }
}
