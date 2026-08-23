import com.catshadow.wificracker.QrEncoder;

public class QrProbe {
    public static void main(String[] args) {
        QrEncoder.QrCode qr = QrEncoder.encode("WIFI:S:HomeFibre_5G;T:WPA;P:wlan7f9987;;");
        boolean[][] m = qr.modules;
        int[][] checks = {{0,0},{0,24},{24,0},{17,8},{17,6},{18,18},{16,16},{17,17},{16,18},{18,16}};
        for (int[] c : checks) {
            System.out.println("m[" + c[0] + "][" + c[1] + "] = " + m[c[0]][c[1]] + " (size=" + qr.size + ")");
        }
    }
}