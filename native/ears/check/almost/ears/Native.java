package almost.ears;

/** The same names as Native.kt, without Kotlin: says a WAV (16 kHz, mono, 16 bit) back as text, to check the library. */
public final class Native {
    native long load(String asr, String vad, int threads);
    native byte[] why();
    native byte[] langs(long models);
    native long open(long models, String lang);
    native byte[] push(long session, float[] pcm, int n);
    native byte[] finish(long session);
    native void close(long session);
    native void free(long models);

    public static void main(String[] a) throws Exception {
        System.load(new java.io.File(a[0]).getAbsolutePath());
        Native n = new Native();
        long m = n.load(a[1], a[2], 2);
        if (m == 0) throw new Exception(new String(n.why(), "UTF-8"));
        byte[] w = java.nio.file.Files.readAllBytes(java.nio.file.Path.of(a[4]));
        long s = n.open(m, a[3]);
        if (s == 0) throw new Exception(new String(n.why(), "UTF-8"));
        StringBuilder out = new StringBuilder();
        for (int at = 44; at + 1 < w.length; at += 1600) {
            int k = Math.min(800, (w.length - at) / 2);
            float[] x = new float[k];
            for (int i = 0; i < k; i++) x[i] = (short) ((w[at + 2 * i] & 255) | w[at + 2 * i + 1] << 8) / 32768f;
            add(out, n.push(s, x, k));
        }
        add(out, n.finish(s));
        n.close(s);
        n.free(m);
        System.out.println(out.toString().trim());
    }

    private static void add(StringBuilder out, byte[] b) throws Exception {
        if (b == null) return;
        for (String l : new String(b, "UTF-8").split("\n")) {
            if (l.startsWith("R")) out.setLength(0);
            if (l.startsWith("C") || l.startsWith("R")) out.append(l.substring(1).replace('\u001f', ' ').replace("\u001e", "")).append(' ');
        }
    }
}
