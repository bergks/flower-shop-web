import java.security.SecureRandom;
import java.util.HexFormat;
import org.springframework.security.crypto.bcrypt.BCrypt;

class DemoPasswords {
    public static void main(String[] args) {
        var random = new SecureRandom();
        for (int i = 0; i < 4; i++) {
            byte[] bytes = new byte[16];
            random.nextBytes(bytes);
            String password = HexFormat.of().formatHex(bytes);
            System.out.println(password + " " + BCrypt.hashpw(password, BCrypt.gensalt(10)));
        }
    }
}
