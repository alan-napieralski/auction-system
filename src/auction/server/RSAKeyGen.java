package auction.server;

import java.io.*;
import java.security.*;
import java.nio.file.Files;
import java.nio.file.Paths;

public class RSAKeyGen {

    public static void main(String[] args) {
        // Path to store the generated RSA keys with .key extension (raw binary format)
        File publicKeyFile = new File("keys/server_public.key");
        File privateKeyFile = new File("keys/server_private.key");

        try {
            // Check if the files exist and delete them if necessary
            if (publicKeyFile.exists()) {
                boolean deleted = publicKeyFile.delete();
                if (deleted) {
                    System.out.println("Existing public key file deleted.");
                } else {
                    System.err.println("Failed to delete existing public key file.");
                    return;
                }
            }
            if (privateKeyFile.exists()) {
                boolean deleted = privateKeyFile.delete();
                if (deleted) {
                    System.out.println("Existing private key file deleted.");
                } else {
                    System.err.println("Failed to delete existing private key file.");
                    return;
                }
            }
        } catch (Exception e) {
            System.out.println("Error: Failed checking/deleting key files");
            e.printStackTrace();
        }

        try {
            // generate RSA key pair (2048-bit)
            KeyPairGenerator keyPairGenerator = KeyPairGenerator.getInstance("RSA");
            keyPairGenerator.initialize(2048);
            KeyPair keyPair = keyPairGenerator.generateKeyPair();

            // extract the public and private keys
            PublicKey publicKey = keyPair.getPublic();
            PrivateKey privateKey = keyPair.getPrivate();

            // save the keys to their files in raw binary format
            saveKeyToFile(publicKey, publicKeyFile);
            saveKeyToFile(privateKey, privateKeyFile);

            System.out.println("RSA keys generated and saved successfully.");
        } catch (Exception e) {
            System.out.println("Error: Failed to generate or save RSA keys");
            e.printStackTrace();
        }
    }

    private static void saveKeyToFile(Key key, File keyFile) throws IOException {
        // Write the raw binary data of the key to the file
        Files.write(Paths.get(keyFile.toURI()), key.getEncoded());
        System.out.println("Key saved to " + keyFile.getAbsolutePath());
    }
}

