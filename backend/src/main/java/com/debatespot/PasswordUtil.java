package com.debatespot;

import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;
import java.security.SecureRandom;
import java.util.Base64;

public class PasswordUtil {
  private static final SecureRandom RANDOM = new SecureRandom();

  public static String hash(String password) {
    byte[] salt = new byte[16];
    RANDOM.nextBytes(salt);
    byte[] derived = pbkdf2(password.toCharArray(), salt);
    return "PBKDF2$" + Base64.getEncoder().encodeToString(salt) + "$" +
      Base64.getEncoder().encodeToString(derived);
  }

  public static boolean verify(String password, String encoded) {
    try {
      String[] parts = encoded.split("\\$");
      if (parts.length != 3) return false;
      byte[] salt = Base64.getDecoder().decode(parts[1]);
      byte[] expected = Base64.getDecoder().decode(parts[2]);
      byte[] actual = pbkdf2(password.toCharArray(), salt);
      int difference = expected.length ^ actual.length;
      for (int i = 0; i < expected.length && i < actual.length; i++) difference |= expected[i] ^ actual[i];
      return difference == 0;
    } catch (Exception error) {
      return false;
    }
  }

  private static byte[] pbkdf2(char[] password, byte[] salt) {
    try {
      PBEKeySpec spec = new PBEKeySpec(password, salt, 120000, 256);
      return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).getEncoded();
    } catch (Exception error) {
      throw new IllegalStateException("Password hashing is unavailable.", error);
    }
  }
}
