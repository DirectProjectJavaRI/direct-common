package org.nhindirect.common.crypto.tools.commands;

import java.io.FileInputStream;
import java.io.InputStream;
import java.security.PublicKey;
import org.bouncycastle.asn1.ASN1ObjectIdentifier;
import org.bouncycastle.asn1.nist.NISTObjectIdentifiers;
import org.bouncycastle.asn1.pkcs.IssuerAndSerialNumber;
import org.bouncycastle.asn1.x509.PrivateKeyPossessionStatement;
import org.bouncycastle.asn1.x509.SubjectPublicKeyInfo;
import org.bouncycastle.cert.jcajce.JcaX509CertificateHolder;
import org.bouncycastle.operator.jcajce.JcaContentVerifierProviderBuilder;
import org.bouncycastle.pkcs.PKCS10CertificationRequest;
import java.io.BufferedReader;
import java.io.File;
import java.io.InputStreamReader;
import java.lang.reflect.Method;
import java.math.BigInteger;
import java.security.AlgorithmParameters;
import java.security.Key;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.KeyStore;
import java.security.MessageDigest;
import java.security.PrivateKey;
import java.security.Provider;
import java.security.SecureRandom;
import java.security.Security;
import java.security.Signature;
import java.security.cert.CertificateFactory;
import java.security.cert.X509Certificate;
import java.util.List;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Calendar;
import java.util.Collection;
import java.util.Date;
import java.util.Enumeration;
import java.util.Map;
import java.util.Random;
import java.util.Vector;
import java.util.Map.Entry;

import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.IvParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import javax.security.auth.x500.X500Principal;

import org.apache.commons.codec.binary.Base64;
import org.apache.commons.io.FileUtils;
import org.apache.commons.lang3.StringUtils;
import org.bouncycastle.asn1.pkcs.PKCSObjectIdentifiers;
import org.bouncycastle.asn1.x500.X500Name;
import org.bouncycastle.asn1.x509.BasicConstraints;
import org.bouncycastle.asn1.x509.ExtendedKeyUsage;
import org.bouncycastle.asn1.x509.Extension;
import org.bouncycastle.asn1.x509.ExtensionsGenerator;
import org.bouncycastle.asn1.x509.GeneralName;
import org.bouncycastle.asn1.x509.GeneralNames;
import org.bouncycastle.asn1.x509.KeyPurposeId;
import org.bouncycastle.asn1.x509.KeyUsage;
import org.bouncycastle.cert.X509CertificateHolder;
import org.bouncycastle.cert.jcajce.JcaX509CertificateConverter;
import org.bouncycastle.cert.jcajce.JcaX509v3CertificateBuilder;
import org.bouncycastle.crypto.prng.VMPCRandomGenerator;
import org.bouncycastle.operator.ContentSigner;
import org.bouncycastle.operator.jcajce.JcaContentSignerBuilder;
import org.bouncycastle.pkcs.PKCS10CertificationRequestBuilder;
import org.bouncycastle.pkcs.jcajce.JcaPKCS10CertificationRequestBuilder;
import org.nhindirect.common.crypto.MutableKeyStoreProtectionManager;
import org.nhindirect.common.crypto.WrappableKeyProtectionManager;
import org.nhindirect.common.crypto.impl.AbstractPKCS11TokenKeyStoreProtectionManager;
import org.nhindirect.common.crypto.tools.commands.printers.KeyPrinter;
import org.nhindirect.common.tooling.Command;
import org.nhindirect.common.tooling.StringArrayUtil;


public class PKCS11Commands 
{		
	static
	{
		Security.addProvider(new org.bouncycastle.jce.provider.BouncyCastleProvider());
	}
	
    private static final String LIST_SECRET_KEYS = "Lists secret keys in the HSM";
	
    private static final String LIST_ALL_KEYS = "Lists all keys in the HSM";
    
    private static final String ADD_RANDOM_SECRET_KEY = "Creates a new named random AES128 secret key\r\n" +
    		"\r\n  keyName" +
            "\r\n\t keyName: The unique name of the new secret key.  Place the key name in quotes (\"\") if there are spaces in the name."; 
 
    private static final String ADD_USER_SECRET_KEY = "Creates a new named AES128 secret key via user entered text\r\n" +
    		"\r\n  keyName keyText" +
            "\r\n\t keyName: The unique name of the new secret key.  Place the key name in quotes (\"\") if there are spaces in the name." +
            "\r\n\t keyText: The user entered key text.  Place the text in quotes (\"\") if there are spaces in the text.";   
    
    private static final String REMOVE_KEY = "Removes a new named key\r\n " +
    		"\r\n  keyName" +
            "\r\n\t keyName: The unique name of the secret key.  Place the key name in quotes (\"\") if there are spaces in the name.";

    private static final String CREATE_KEY_PAIR = "Creates a new public/private key pair." +
    		"\r\n  keyName [keySize] [algorithm] " +
            "\r\n\t keyName: The key name given to the key pair." +
            "\r\n\t keySize: Optional key size.  RSA: modulus length, default 2048.  ML-DSA: 44, 65 (default), or 87.  ML-KEM: 512, 768 (default), or 1024." +
            "\r\n\t algorithm: Optional key algorithm: RSA (default), ML-DSA, or ML-KEM.  To use the default size, give the algorithm in place of keySize.";
    
    private static final String RSA = "RSA";
    
    private static final String ML_DSA = "ML-DSA";
    
    private static final String ML_KEM = "ML-KEM";
    
    private static final List<String> KEY_PAIR_ALGORITHMS = Arrays.asList(RSA, ML_DSA, ML_KEM);
    
    private static final String EXPORT_PUBLIC_KEY = "Exports the public key of a key pair." +
    		"\r\n  keyName [file] " +
            "\r\n\t keyName: The key name given to the key pair." +
            "\r\n\t file: Optional name of the file to export to.  By default, that key name name will be use.";
    
    private static final String EXPORT_PUB_KEY_CERTIFICATE = "Exports the certificate associated with a key pair." +
    		"\r\n  keyName [file] " +
            "\r\n\t keyName: The key name given to the key pair." +
            "\r\n\t file: Optional name of the file to export to.  By default, that key name name will be use.";
    
    private static final String EXPORT_PRIVATE_KEY = "Exports the private key of a key pair in wrapped format.  NOTE, some devices may not allow exporting of private keys." +
    		"\r\n  keyName wrapperKeyName [file] " +
            "\r\n\t keyName: The key name given to the key pair." +
            "\r\n\t wrapperKeyName: The key name given to secret key used to wrap the private key." +    		
            "\r\n\t file: Optional name of the file to export to.  By default, that key name name will be use.";
   
    private static final String UPDATE_PUB_KEY_CERT = "Updates the certificate associated with a key pair.  The public key MUST match the existing public key.\r\n " +
    		"\r\n  keyName keyName " +
    		"\r\n\t  certFileName Full path of the certificate file in der format " +      		
    		"\r\n\t  keyName The key entry name of the key pair that will be updated with the new cert ";
    
    private static final String CREATE_CSR = "Creates a certificate signing request using a stored RSA, ML-DSA, or ML-KEM key pair.  Certificates are specific to DirectProject use cases.\r\n " +
    		"\r\n  keyName commonName subjectAltName keyUsage [additionalRDNattributes] [signingKey=name] [signingCert=file]" +
    		"\r\n\t  keyName The name of the key pair used in the CSR " +     
    		"\r\n\t  commonName The certificate common name attribute used in the subject RDN field.  Do not start with \"CN=\"; it will be assumed. " +    
    		"\r\n\t  subjectAltName The subject alternative name. " +     
    		"\r\n\t  keyUsage The key usage of the certificate.  Valid value are DigitalSignature, KeyEncipherment, and DualUse.  "
    			+ "ML-DSA keys require DigitalSignature and ML-KEM keys require KeyEncipherment." +     
    		"\r\n\t  additionalRDNattributes One or more optional subject RDN fields.  Each of these MUST start with the field name.  "
    			+ "Example: C=US S=Missouri.  Separate each field with a space.  Use quotes \"\" if a field has a space in the field's value." +
    		"\r\n\t  signingKey Required for ML-KEM keys only, as they cannot sign their own request (RFC 9883).  The name of an RSA or ML-DSA key pair " +
    			"that already has a certificate issued by the CA.  The subject should be the same as in that certificate." +
    		"\r\n\t  signingCert Optional file containing the certificate of the signingKey.  By default, the certificate stored with the signingKey is used.";

    private static final String SIGNING_KEY_OPTION = "signingKey=";
    
    private static final String SIGNING_CERT_OPTION = "signingCert=";
    
    // id-at-statementOfPossession from RFC 9883
    private static final ASN1ObjectIdentifier STATEMENT_OF_POSSESSION = new ASN1ObjectIdentifier("1.3.6.1.4.1.22112.2.1");

    private static final String UNWRAP_KEY = "Checks that a private key can be unwrapped using a protected wrapper AES key\r\n " +
    		"\r\n  wrapperKeyName file " +
            "\r\n\t wrapperKeyName: The key name given to secret key used to unwrap the private key." +    		
            "\r\n\t file: The name of the file that contains the wrapped private key.";    		
    
    private static final String MESSAGE_SIGN_PROFILING = "Runs a test of signing x number of messages and reports the speed" +
    		"\r\n privateKeyName numSigsPerThread [numThreads]" +
            "\r\n\t wrapperKeyName: The key name given to secret key used to unwrap the private key." +    		
            "\r\n\t numSigs: The number of signatures to perform per thread." + 
            "\r\n\t numThreads: Optional number of threads that will execute signature.  Default is 1.  Max number is 20" ;    	
    
    /*
    private static final String IMPORT_P12_FILE_FOR_TEMP_KEY = "Imports a p12 file and creates a temporary private key entry.\r\n " +
    		"\r\n  p12FileName keyStorePass privKeyPass " +
    		"\r\n\t  p12FileName Full path of the p12 file " +      		
    		"\r\n\t  keyStorePass Optional keystore password.  Using empty quotes if empty " +
    		"\r\n\t  privKeyPass Optional private key password.  Using empty quotes if empty ";
    */
    
    private static final String IMPORT_P12_FILE = "Imports a p12 file and creates an store entry in the HSM.\r\n " +
    		"\r\n  p12FileName entryName keyStorePass privKeyPass " +
    		"\r\n\t  p12FileName Full path of the p12 file " +  
    		"\r\n\t  entryName Name that the private key will be given in the key store. " +     		
    		"\r\n\t  keyStorePass Optional keystore password.  Using empty quotes if empty " +
    		"\r\n\t  privKeyPass Optional private key password.  Using empty quotes if empty ";
    
    private static final String TEST_OAEP_ENC_DEC = "Tests the RSA OAEP decryption.\r\n " +
    		"\r\n  privateKeyName file" +
    		"\r\n\t  privateKeyName The private key used to decrypt the data " +      		
    		"\r\n\t  file File containing the data to decrypt "; 
  
    private static final String LIST_SLOTS = "For Gemalto Luna based devices, lists the available slots..\r\n ";
    
    /*
    private static final String INFINITE_READ = "Enters an infinite loop for reading secret keys\r\n";
    */
    
    protected final KeyPrinter keyPrinter;
    
	protected final MutableKeyStoreProtectionManager mgr; 
	
	public PKCS11Commands(MutableKeyStoreProtectionManager mgr)
	{
		this.mgr = mgr;
		this.keyPrinter = new KeyPrinter();
	}
	
	@Command(name = "ListSecretKeys", usage = LIST_SECRET_KEYS)
    public void listCerts(String[] args)
	{
		try
		{
			
			// get all of the data from the token
			final Map<String, Key> keys = mgr.getAllKeys();
			
			if (keys.isEmpty())
				System.out.println("No keys found");
			
			else
			{
				final Collection<KeyModel> models = new ArrayList<KeyModel>();
				
				for (Entry<String, Key> entry : keys.entrySet())
				{
					char[] keyText = (entry.getValue().getEncoded() != null) ? "*****".toCharArray() : "Not Extractable".toCharArray();
						
					final KeyModel keyModel = new KeyModel(entry.getKey(), entry.getValue(), keyText);
					models.add(keyModel);
				}
				
				keyPrinter.printRecords(models);
			}
		}
		catch (Exception e)
		{
			e.printStackTrace();
		}

	}
	
	@Command(name = "ListAllKeys", usage = LIST_ALL_KEYS)
    public void listAllKeys(String[] args)
	{
		try
		{

			
			final KeyStore ks = mgr.getKS();
			
			
			
			// get all of the data from the token
			final Enumeration<String> aliases = ks.aliases();
			
			if (!aliases.hasMoreElements())
				System.out.println("No keys found");
			
			else
			{
				final Collection<KeyModel> models = new ArrayList<KeyModel>();
				
				while (aliases.hasMoreElements())
				{	
					final String alias = aliases.nextElement();
					
					
					if (ks.isKeyEntry(alias))
					{
						final Key key = ks.getKey(alias, null);
						
						
						char[] keyText = (key.getEncoded() != null) ? "*****".toCharArray() : "Not Extractable".toCharArray();
						
						final KeyModel keyModel = new KeyModel(alias, key, keyText);
						models.add(keyModel);
					}
				}
				
				keyPrinter.printRecords(models);
			}
		}
		catch (Exception e)
		{
			e.printStackTrace();
		}

	}
	
	@Command(name = "CreateRandomSecretKey", usage = ADD_RANDOM_SECRET_KEY)
    public void addRandomSecretKey(String[] args)
	{
		final String keyName = StringArrayUtil.getRequiredValue(args, 0);
		
		// generate a new random secret key
		try
		{
			final KeyGenerator keyGen = KeyGenerator.getInstance("AES", mgr.getKS().getProvider().getName());
			keyGen.init(128); 
			final SecretKey key = keyGen.generateKey();
			
			mgr.clearKey(keyName);
			mgr.setKey(keyName, key);
		}
		catch (Exception e)
		{
			System.err.println("Failed to add new random secret key: " + e.getMessage());
			e.printStackTrace();
		}
	}
	
	@Command(name = "CreateUserSecretKey", usage = ADD_USER_SECRET_KEY)
    public void addUserSecretKey(String[] args)
	{
		final String keyName = StringArrayUtil.getRequiredValue(args, 0);
		final String keyText = StringArrayUtil.getRequiredValue(args, 1);
		
		try
		{		
			byte[] key = keyText.getBytes("UTF-8");
			MessageDigest sha = MessageDigest.getInstance("SHA-1");
			key = sha.digest(key);
			key = Arrays.copyOf(key, 16); // use only first 128 bitc
			
			mgr.clearKey(keyName);
			mgr.setKey(keyName, new SecretKeySpec(key, "AES"));
		}
		catch (Exception e)
		{
			System.err.println("Failed to add new random secret key: " + e.getMessage());
			e.printStackTrace();
		}
	}
	
	@Command(name = "RemoveKey", usage = REMOVE_KEY)
    public void removeSecretKey(String[] args)
	{
		String keyName = StringArrayUtil.getRequiredValue(args, 0);
		
		// remove secret key
		try
		{
			
			mgr.clearKey(keyName);
		}
		catch (Exception e)
		{
			System.err.println("Failed to add new random secret key: " + e.getMessage());
		}
	}
	
	@Command(name = "TestSignatureSpeed", usage = MESSAGE_SIGN_PROFILING)
    public void testSignatureSpeed(String[] args)
    {
		final String alias = StringArrayUtil.getRequiredValue(args, 0);
		final int numSigs = Integer.parseInt(StringArrayUtil.getRequiredValue(args, 1));
		int numThreads = Integer.parseInt(StringArrayUtil.getOptionalValue(args, 2, "1"));
		
		if (numThreads < 1)
		{
			System.out.println("Number of threads cannot be less than 1.  Setting number of threads to 1");
			numThreads = 1;
		}
		else if (numThreads > 20)
		{
			System.out.println("Number of thread cannot be greater than 20.  Setting number of threads to 20");
			numThreads = 20;
		}
		
		try
		{

			final KeyStore ks = mgr.getKS();

			final PrivateKey privKey = (PrivateKey)ks.getKey(alias, "".toCharArray());
			if (privKey == null)
			{
				System.out.println("Key name " + alias + " does not contain a private key");
				return;
			}

			
			// create some random bytes
			byte[] b = new byte[2048];
			new Random().nextBytes(b);
			
			// generate a SHA256 hash
			MessageDigest dig = MessageDigest.getInstance("SHA256", "BC");  
			dig.update(b);
			byte[] digest = dig.digest();
			
			// now perform the operations
			final SigTestThread[] sigThreads = new SigTestThread[numThreads];
			final Thread[] thrds = new Thread[numThreads];
			long startTime = System.currentTimeMillis();
			for (int idx = 0; idx < numThreads; ++idx)
			{
				sigThreads[idx] = new SigTestThread(numSigs, digest, privKey, ks.getProvider());
				thrds[idx] = new Thread(sigThreads[idx]);
				thrds[idx].setDaemon(true);
				thrds[idx].setName("SigThread" + idx);
				thrds[idx].start();
			}
			
			// wait for each thread to die
			for (int idx = 0; idx < numThreads; ++idx)
				thrds[idx].join();
			
			long totalTime = System.currentTimeMillis() - startTime;
			
			int totalNumSigs = numSigs * numThreads;
			
			// get seconds
			int secs = (int)totalTime / 1000;
			int averageSpeed =  totalNumSigs / secs;
			
			System.out.println("\r\nTotal runtime: " + totalTime + "ms.");
			System.out.println("\r\nNumber of signatures: " + totalNumSigs);			
			System.out.println("Average speed: " + averageSpeed + " signatures per second.");
			
		}
		catch (Exception e)
		{
			System.err.println("Failed to test key signatures: " + e.getMessage());
		}
		
    }
	
	
	@Command(name = "TestKeyUnwrap", usage = UNWRAP_KEY)
    public void testKeyUnwrap(String[] args)
    {
		final String wrapperAlias = StringArrayUtil.getRequiredValue(args, 0);
		final String file = StringArrayUtil.getRequiredValue(args, 1);
		
		try
		{
			final byte[] wrappedData = FileUtils.readFileToByteArray(new File(file));
			
			final KeyStore ks = mgr.getKS();
			
			// get the wrapper key
			final Key wrapperKey = mgr.getKey(wrapperAlias);
			if (wrapperKey == null)
			{
				System.out.println("Wrapper key with name " + wrapperKey + " does not exist.");
				return;
			}
			
			if (wrapperKey.getAlgorithm().startsWith("AES"))
			{
				final IvParameterSpec iv = new IvParameterSpec(AbstractPKCS11TokenKeyStoreProtectionManager.IV_BYTES);
				
				final Cipher unwrapCipher = Cipher.getInstance("AES/CBC/PKCS5Padding", ks.getProvider().getName());
				unwrapCipher.init(Cipher.UNWRAP_MODE, wrapperKey, iv);
				
				final Key unwrappedKey = unwrapCipher.unwrap(wrappedData, "RSA", Cipher.PRIVATE_KEY);	
				
				System.out.println("Succesfully unwrapped private key.  Private key class: " + unwrappedKey.getClass().getName());
			}
			else
			{
				System.out.println("Wrapper key must be an AES key.");
			}
		}
		catch (Exception e)
		{
			e.printStackTrace();
			System.err.println("Failed to unwrap private key: " + e.getMessage());
		}
    }
	
	@Command(name = "ExportPrivateKey", usage = EXPORT_PRIVATE_KEY)
    public void exportPrivateKey(String[] args)
	{
		final String alias = StringArrayUtil.getRequiredValue(args, 0);
		final String wrapperAlias = StringArrayUtil.getRequiredValue(args, 1);
		final String file = StringArrayUtil.getOptionalValue(args, 2, alias + "-privKey.der");
		
		try
		{
			final KeyStore ks = mgr.getKS();
			
			// get the wrapper key
			final Key wrapperKey = mgr.getKey(wrapperAlias);
			if (wrapperKey == null)
			{
				System.out.println("Wrapper key with name " + wrapperKey + " does not exist.");
				return;
			}
			
			if (!ks.containsAlias(alias))
			{
				System.out.println("Private key with name " + alias + " does not exist.");
				return;
			}
			
			final PrivateKey privKey = (PrivateKey)ks.getKey(alias, "".toCharArray());
			if (privKey == null)
			{
				System.out.println("Key name " + alias + " does not contain a private key");
				return;
			}
			
			// the algorithm used to wrap the key depends on the key type
			Cipher myWrapper = null;
			if (wrapperKey.getAlgorithm().startsWith("AES"))
			{
				myWrapper = Cipher.getInstance("AES/CBC/PKCS5Padding", ks.getProvider().getName());
				AlgorithmParameters mAlgParams = null;
				try
				{
					mAlgParams = AlgorithmParameters.getInstance("IV", ks.getProvider().getName());
					mAlgParams.init(new IvParameterSpec(AbstractPKCS11TokenKeyStoreProtectionManager.IV_BYTES));
				}
				catch (Exception e)
				{
					
				}
				if (mAlgParams == null)
					myWrapper.init(Cipher.WRAP_MODE, wrapperKey, new IvParameterSpec(AbstractPKCS11TokenKeyStoreProtectionManager.IV_BYTES));	
				else
					myWrapper.init(Cipher.WRAP_MODE, wrapperKey, mAlgParams);				
			}
			else if (wrapperKey.getAlgorithm().startsWith("RSA"))
			{
				myWrapper = Cipher.getInstance("RSA/ECB/NoPadding", ks.getProvider().getName());
	            myWrapper.init(Cipher.WRAP_MODE, wrapperKey);
			}
            
            byte[] wrappedKey = null;
            
            try
            {
            	wrappedKey = myWrapper.wrap(privKey);
            }
            catch (Exception e)
            {
            	System.out.println("Private key with name " + alias + " could not be extracted.  Your hardware may not allow exporting of private keys or "
            			+ "attributes on the key may not allow the key to be exported.  \r\nError message: " + e.getMessage());
            	
            	e.printStackTrace();
            	
            	return;
            }
            final File fl = new File(file);
            FileUtils.writeByteArrayToFile(fl, wrappedKey);
			
			System.out.println("Wrapped private key written to file " + fl.getAbsolutePath());
		}
		catch (Exception e)
		{
			e.printStackTrace();
			System.err.println("Failed to export private key: " + e.getMessage());
		}
	}
	
	@Command(name = "ExportPublicKey", usage = EXPORT_PUBLIC_KEY)
    public void exportPublicKey(String[] args)
	{
		final String alias = StringArrayUtil.getRequiredValue(args, 0);
		final String file = StringArrayUtil.getOptionalValue(args, 1, alias + "-publicKey.der");
		
		try
		{
			final KeyStore ks = mgr.getKS();
		
			if (!ks.containsAlias(alias))
			{
				System.out.println("Entry with key name " + alias + " does not exist.");
				return;
			}
			
			final X509Certificate cert = (X509Certificate)ks.getCertificate(alias);
			if (cert == null)
			{
				System.out.println("Key name " + alias + " does not contain a public key");
				return;
			}
			
			final File fl = new File(file);
			FileUtils.writeByteArrayToFile(fl, cert.getPublicKey().getEncoded());
			
			System.out.println("Public key written to file " + fl.getAbsolutePath());
		}
		catch (Exception e)
		{
			e.printStackTrace();
			System.err.println("Failed to export public key: " + e.getMessage());
		}
	}
	

	
	@SuppressWarnings("deprecation")
	@Command(name = "CreateCSR", usage = CREATE_CSR)
    public void createCSR(String[] args)
	{
		
		final String alias = StringArrayUtil.getRequiredValue(args, 0);
		final String commonName = StringArrayUtil.getRequiredValue(args, 1);
		final String subjectAltName = StringArrayUtil.getRequiredValue(args, 2);
		final String keyUsage = StringArrayUtil.getRequiredValue(args, 3);

		// make sure we have a valid keyUsage
		if (!(keyUsage.compareToIgnoreCase("DigitalSignature") == 0 || keyUsage.compareToIgnoreCase("KeyEncipherment") == 0  ||
				keyUsage.compareToIgnoreCase("DualUse") == 0))
		{
			System.out.println("Invalid key usage.");
			return;
		}
		
		final Vector<String> additionalRDNFields = new Vector<String>();
		String signingKeyName = "";
		String signingCertFile = "";
		int cnt = 4;
		String rdnField;
		do
		{
			rdnField = StringArrayUtil.getOptionalValue(args, cnt++, "");
			if (rdnField.startsWith(SIGNING_KEY_OPTION))
				signingKeyName = rdnField.substring(SIGNING_KEY_OPTION.length());
			else if (rdnField.startsWith(SIGNING_CERT_OPTION))
				signingCertFile = rdnField.substring(SIGNING_CERT_OPTION.length());
			else if (!StringUtils.isEmpty(rdnField))
				additionalRDNFields.add(rdnField);
		} while(!StringUtils.isEmpty(rdnField));
		
		try
		{
			final KeyStore ks = mgr.getKS();
			
			if (!ks.containsAlias(alias))
			{
				System.out.println("Entry with key name " + alias + " does not exist.");
				return;
			}
			
			final X509Certificate storedCert = (X509Certificate)ks.getCertificate(alias);
			if (storedCert == null)
			{
				System.out.println("Key name " + alias + " does not contain a certificate.  This key may not be a key pair.");
				return;
			}
			
			final PrivateKey privKey = (PrivateKey)ks.getKey(alias, "".toCharArray());
			if (privKey == null)
			{
				System.out.println("Failed to obtain private key.  This key may not be a key pair.");
				return;
			}
			
			final String keyAlgorithm = getPostQuantumAlgorithm(storedCert.getPublicKey());
			final boolean isMlKem = keyAlgorithm != null && keyAlgorithm.startsWith(ML_KEM);
			
			if (isMlKem && keyUsage.compareToIgnoreCase("KeyEncipherment") != 0)
			{
				System.out.println(keyAlgorithm + " keys can only be used for KeyEncipherment.");
				return;
			}
			
			if (keyAlgorithm != null && !isMlKem && keyUsage.compareToIgnoreCase("DigitalSignature") != 0)
			{
				System.out.println(keyAlgorithm + " keys can only be used for DigitalSignature.");
				return;
			}
			
			// ML-KEM keys cannot sign, so the request is signed by another key pair that already has a certificate
			PrivateKey signingKey = privKey;
			X509Certificate signingCert = null;
			if (isMlKem)
			{
				if (signingKeyName.isEmpty())
				{
					System.out.println(keyAlgorithm + " keys cannot sign a request.  Add " + SIGNING_KEY_OPTION + "name, naming a signing key pair that has a certificate issued by your CA.");
					return;
				}
				
				signingKey = ks.containsAlias(signingKeyName) ? (PrivateKey)ks.getKey(signingKeyName, "".toCharArray()) : null;
				if (signingKey == null)
				{
					System.out.println("Signing key " + signingKeyName + " does not exist or is not a key pair.");
					return;
				}
				
				if (signingCertFile.isEmpty())
					signingCert = (X509Certificate)ks.getCertificate(signingKeyName);
				else
				{
					try (InputStream in = new FileInputStream(signingCertFile))
					{
						signingCert = (X509Certificate)CertificateFactory.getInstance("X.509", "BC").generateCertificate(in);
					}
				}
				
				// a new key pair only has a self signed placeholder certificate, which a CA cannot accept
				if (signingCert == null || signingCert.getSubjectX500Principal().equals(signingCert.getIssuerX500Principal()))
				{
					System.out.println("Signing key " + signingKeyName + " has no certificate issued by a CA.  Use UpdateKeyPairCert or " + SIGNING_CERT_OPTION + "file.");
					return;
				}
				
				final boolean[] certUsage = signingCert.getKeyUsage();
				if (certUsage != null && !certUsage[0] && !certUsage[1])
				{
					System.out.println("The certificate of signing key " + signingKeyName + " is not allowed to sign.");
					return;
				}
			}
			else if (!signingKeyName.isEmpty() || !signingCertFile.isEmpty())
			{
				System.out.println("signingKey and signingCert only apply to ML-KEM keys.");
				return;
			}
			
			// create the CSR
			
			//  create the extensions that we want
			final ExtensionsGenerator extsGen = new ExtensionsGenerator();
			
			// Key Usage
			int usage;
			if (keyUsage.compareToIgnoreCase("KeyEncipherment") == 0)
				usage = KeyUsage.keyEncipherment;
			else if (keyUsage.compareToIgnoreCase("DigitalSignature") == 0)
				usage = KeyUsage.digitalSignature;
			else
				usage = KeyUsage.keyEncipherment | KeyUsage.digitalSignature;
			
			extsGen.addExtension(Extension.keyUsage, true, new KeyUsage(usage));
			
			// Subject Alt Name
	    	int nameType = subjectAltName.contains("@") ? GeneralName.rfc822Name : GeneralName.dNSName;
	    	final GeneralNames altName = new GeneralNames(new GeneralName(nameType, subjectAltName));
	    	extsGen.addExtension(Extension.subjectAlternativeName, false, altName);
			
			// Extended Key Usage
			ExtendedKeyUsage eku = new ExtendedKeyUsage(KeyPurposeId.id_kp_emailProtection);
			
			
			extsGen.addExtension(Extension.extendedKeyUsage, false, eku);
			
			// Basic constraint
			final BasicConstraints bc = new BasicConstraints(false);
			extsGen.addExtension(Extension.basicConstraints, true, bc);
			
	        
			// create the DN
			final StringBuilder dnBuilder = new StringBuilder("CN=").append(commonName);
			
			for (String field : additionalRDNFields)
				dnBuilder.append(",").append(field);
			
			final X500Principal subjectPrin = new X500Principal(dnBuilder.toString());
			
			//final X509Principal xName = new X509Principal(true, subjectPrin.getName());
			PKCS10CertificationRequestBuilder builder = new JcaPKCS10CertificationRequestBuilder(subjectPrin, storedCert.getPublicKey());
			builder.setAttribute(PKCSObjectIdentifiers.pkcs_9_at_extensionRequest, extsGen.generate());
			
			String signingAlgorithm = keyAlgorithm;
			if (isMlKem)
			{
				final X509CertificateHolder signingHolder = new JcaX509CertificateHolder(signingCert);
				builder.addAttribute(STATEMENT_OF_POSSESSION, new PrivateKeyPossessionStatement(
						new IssuerAndSerialNumber(signingHolder.getIssuer(), signingHolder.getSerialNumber()), signingHolder.toASN1Structure()));
				
				signingAlgorithm = getPostQuantumAlgorithm(signingCert.getPublicKey());
				
				if (!signingHolder.getSubject().equals(X500Name.getInstance(subjectPrin.getEncoded())))
					System.out.println("Warning: the subject differs from the signing certificate subject " + signingCert.getSubjectX500Principal() + ".  Your CA may reject the request.");
			}
			
			JcaContentSignerBuilder csBuilder = new JcaContentSignerBuilder(signingAlgorithm == null ? "SHA256withRSA" : signingAlgorithm);
			ContentSigner signer = csBuilder.build(signingKey);
			
			// create the CSR
			final PKCS10CertificationRequest request = builder.build(signer);
			
			if (isMlKem && !request.isSignatureValid(new JcaContentVerifierProviderBuilder().setProvider("BC").build(signingCert.getPublicKey())))
			{
				System.out.println("The signing certificate does not belong to signing key " + signingKeyName + ".");
				return;
			}
			
			final byte[] encodedCSR = request.getEncoded();
			
			final String csrString = "-----BEGIN CERTIFICATE REQUEST-----\r\n"  + Base64.encodeBase64String(encodedCSR) 
			+ "\r\n-----END CERTIFICATE REQUEST-----";
			
			final File csrFile = new File(alias + "-CSR.pem");
			FileUtils.writeStringToFile(csrFile, csrString);
			
			System.out.println("CSR written to " + csrFile.getAbsolutePath());

		}
		catch (Exception e)
		{
			e.printStackTrace();
			System.err.println("Failed to create CSR : " + e.getMessage());
		}
	}
	
	@Command(name = "CreateKeyPair", usage = CREATE_KEY_PAIR)
    public void createKeyPair(String[] args)
	{
		final String alias = StringArrayUtil.getRequiredValue(args, 0);
		String keySize = StringArrayUtil.getOptionalValue(args, 1, "");
		String requestedAlgorithm = StringArrayUtil.getOptionalValue(args, 2, "");
		
		// allow the algorithm to be given without a key size
		if (requestedAlgorithm.isEmpty() && getKeyPairAlgorithm(keySize) != null)
		{
			requestedAlgorithm = keySize;
			keySize = "";
		}
		
		final String algorithm = requestedAlgorithm.isEmpty() ? RSA : getKeyPairAlgorithm(requestedAlgorithm);
		if (algorithm == null)
		{
			System.err.println("Unsupported key algorithm " + requestedAlgorithm + ".  Select one of: " + String.join(", ", KEY_PAIR_ALGORITHMS));
			return;
		}
		
		final List<String> parameterSizes = algorithm.equals(ML_DSA) ? Arrays.asList("44", "65", "87") :
			algorithm.equals(ML_KEM) ? Arrays.asList("512", "768", "1024") : null;
		
		if (keySize.isEmpty())
			keySize = algorithm.equals(ML_DSA) ? "65" : algorithm.equals(ML_KEM) ? "768" : "2048";
		else if (parameterSizes != null && !parameterSizes.contains(keySize))
		{
			System.err.println("Incorrect key size " + keySize + " for " + algorithm + ".  Select one of: " + String.join(", ", parameterSizes));
			return;
		}
		
		// post-quantum algorithm names carry the parameter set
		final String keyAlgorithm = algorithm.equals(RSA) ? RSA : algorithm + "-" + keySize;
		
		// ML-KEM keys cannot sign, so the placeholder certificate of an ML-KEM key pair is signed with ML-DSA
		final String signingKeyAlgorithm = algorithm.equals(ML_KEM) ? "ML-DSA-65" : keyAlgorithm;
		final String signatureAlgorithm = algorithm.equals(RSA) ? "SHA256withRSA" : signingKeyAlgorithm;
				
		try
		{
			
			// create a local keygen for a private key to sign the certificate
			final KeyPairGenerator localKeyGen = KeyPairGenerator.getInstance(signingKeyAlgorithm, "BC");
			
			final KeyPair localKeyPair = localKeyGen.generateKeyPair();
			
			final KeyPairGenerator keyGen = KeyPairGenerator.getInstance(keyAlgorithm, mgr.getKS().getProvider().getName());
			final boolean isLuna = "LunaProvider".equalsIgnoreCase(mgr.getKS().getProvider().getName());
			if (isLuna && algorithm.equals(RSA))
			{
				// Use reflection to avoid compile-time dependency on LunaProvider jar
				final Class<?> builderClass = Class.forName("com.safenet.crypto.spec.LunaKeyGenParameterSpec$Builder");
				final Object builder = builderClass.getConstructor(int.class).newInstance(Integer.parseInt(keySize));
				final Object specBuilt = builderClass.getMethod("setExtractable", boolean.class).invoke(builder, true);
				final Object spec = specBuilt.getClass().getMethod("build").invoke(specBuilt);
				keyGen.initialize((java.security.spec.AlgorithmParameterSpec) spec);
			}
			else if (algorithm.equals(RSA))
			{
				keyGen.initialize(Integer.parseInt(keySize));
			}
	        
			// the RSA parameter spec above cannot be used for post-quantum keys, so Luna is told to make them extractable here
			if (isLuna && !algorithm.equals(RSA))
				setLunaPrivateKeysExtractable(true);
			
	        final KeyPair keyPair;
	        try
	        {
	        	keyPair = keyGen.generateKeyPair();
	        }
	        finally
	        {
				if (isLuna && !algorithm.equals(RSA))
					setLunaPrivateKeysExtractable(false);
	        }
	        // create a self signed certificate
	        final Calendar start = Calendar.getInstance();
	        final Calendar end   = Calendar.getInstance();
	        end.add(Calendar.DAY_OF_MONTH, 3000);

	        final Date notBefore = start.getTime();
	        final Date notAfter  = end.getTime();
	        final X500Name issuer  = new X500Name("CN=test");     
	        final X500Name subject = new X500Name("CN=test"); // same for issuer & subject
	        final BigInteger serial = BigInteger.valueOf(generatePositiveRandom());
	        
	        final JcaX509v3CertificateBuilder certBuilder = new JcaX509v3CertificateBuilder(
	                issuer,
	                serial,
	                notBefore,
	                notAfter,
	                subject,
	                keyPair.getPublic());
	        
	        final ContentSigner signer = new JcaContentSignerBuilder(signatureAlgorithm)
	                .setProvider("BC")
	                .build(localKeyPair.getPrivate());
	        
	        final X509CertificateHolder certHolder = certBuilder.build(signer);
	        
	        final  X509Certificate newCACert = new JcaX509CertificateConverter()
	                .setProvider("BC")
	                .getCertificate(certHolder);
	        
	        mgr.getKS().setKeyEntry(alias, keyPair.getPrivate(), "".toCharArray(), new X509Certificate[] {newCACert});

	        System.out.println(keyAlgorithm + (algorithm.equals(RSA) ? " " + keySize : "") + " key pair created and stored.");
		}
		catch (Exception e)
		{
			e.printStackTrace();
			System.err.println("Failed to generate key pair: " + e.getMessage());
		}
	}
	
	private static String getKeyPairAlgorithm(String name)
	{
		for (String algorithm : KEY_PAIR_ALGORITHMS)
			if (algorithm.equalsIgnoreCase(name))
				return algorithm;
		
		return null;
	}
	
	/**
	 * Gets the signature or KEM algorithm name of an ML-DSA or ML-KEM public key, or null for other keys.  The name is taken from the
	 * key encoding as providers do not all name these algorithms the same way.
	 */
	private static String getPostQuantumAlgorithm(PublicKey key)
	{
		final ASN1ObjectIdentifier oid = SubjectPublicKeyInfo.getInstance(key.getEncoded()).getAlgorithm().getAlgorithm();
		
		if (oid.equals(NISTObjectIdentifiers.id_ml_dsa_44)) return "ML-DSA-44";
		if (oid.equals(NISTObjectIdentifiers.id_ml_dsa_65)) return "ML-DSA-65";
		if (oid.equals(NISTObjectIdentifiers.id_ml_dsa_87)) return "ML-DSA-87";
		if (oid.equals(NISTObjectIdentifiers.id_alg_ml_kem_512)) return "ML-KEM-512";
		if (oid.equals(NISTObjectIdentifiers.id_alg_ml_kem_768)) return "ML-KEM-768";
		if (oid.equals(NISTObjectIdentifiers.id_alg_ml_kem_1024)) return "ML-KEM-1024";
		
		return null;
	}
	
	private static void setLunaPrivateKeysExtractable(boolean extractable) throws ReflectiveOperationException
	{
		// Use reflection to avoid compile-time dependency on LunaProvider jar
		final Class<?> slotManagerClass = Class.forName("com.safenetinc.luna.LunaSlotManager");
		final Object slotManager = slotManagerClass.getMethod("getInstance").invoke(null);
		slotManagerClass.getMethod("setPrivateKeysExtractable", boolean.class).invoke(slotManager, extractable);
	}
	
	private static long generatePositiveRandom()
	{
		Random ranGen;
		long retVal = -1;
		byte[] seed = new byte[8];
		VMPCRandomGenerator seedGen = new VMPCRandomGenerator();
		seedGen.addSeedMaterial(new SecureRandom().nextLong());
		seedGen.nextBytes(seed);
		ranGen = new SecureRandom(seed);
		while (retVal < 1)
		{
			retVal = ranGen.nextLong(); 						
		}
		
		return retVal;
	}
	
	//@Command(name = "InfiniteRead", usage = INFINITE_READ)
	public void infiniteRead(String[] args)
	{
		final InfiniteRead read = new InfiniteRead();
		final Thread thr = new Thread(read);
	
		thr.start();	
	
		InputStreamReader input = new InputStreamReader(System.in);
		BufferedReader reader = new BufferedReader(input);
		try
		{
			reader.readLine();
			
			System.out.println("Stop read triggered.  Waiting for last read.");

			read.stopRunning();
		}
		catch (Exception e)
		{
			
		}
	}
	
	@Command(name = "ListSlots", usage = LIST_SLOTS)
	public void listSlots(String[] args)
	{
		if (!mgr.getKS().getProvider().getName().contains("LunaProvider"))
		{
			System.err.println("Connected token is not Luna device.");
			return;
		}
		
		try
		{
			final Class<?> slotMgrClass = getClass().getClassLoader().loadClass("com.safenetinc.luna.LunaSlotManager");
			final Method getInstanceMethod = slotMgrClass.getMethod("getInstance");
			final Method getNumSlotsMethod = slotMgrClass.getDeclaredMethod("getNumberOfSlots");
			final Method isTokenPresentMethod = slotMgrClass.getDeclaredMethod("isTokenPresent", int.class);
			final Method getTokenLabelMethod = slotMgrClass.getDeclaredMethod("getTokenLabel", int.class);
			
			final Object slotManager = getInstanceMethod.invoke(null);
			final Integer numSlot = (Integer)getNumSlotsMethod.invoke(slotManager);
			System.out.println("Number of slots: " + numSlot);
			
			if (numSlot > 0)
			{
				for (int i = 0; i < numSlot; ++i)
				{
					final Boolean tokenPresent = (Boolean)isTokenPresentMethod.invoke(slotManager, i);
					if (tokenPresent.booleanValue())
					{
						final String tokenLabel = (String)getTokenLabelMethod.invoke(slotManager, i);
						System.out.println("Slot: " + i + " token label: " + tokenLabel);
					}
	
				}
			}
			else
				System.out.println("No slots found.");
		}
		catch (Exception e)
		{
			System.err.println("Error finding slots: " + e.getMessage());
			throw new RuntimeException(e);
		}
	}	
	
	@Command(name = "ExportKeyPairCert", usage = EXPORT_PUB_KEY_CERTIFICATE)
    public void exportPublicKeyCert(String[] args)
	{
		final String alias = StringArrayUtil.getRequiredValue(args, 0);
		final String file = StringArrayUtil.getOptionalValue(args, 1, alias + ".der");
		
		try
		{
			final KeyStore ks = mgr.getKS();
		
			if (!ks.containsAlias(alias))
			{
				System.out.println("Entry with key name " + alias + " does not exist.");
				return;
			}
			
			final X509Certificate storedCert = (X509Certificate)ks.getCertificate(alias);
			if (storedCert == null)
			{
				System.out.println("Key name " + alias + " does not contain a certificate that can be exported.  This key may not be a key pair.");
				return;
			}
			
			final File fl = new File(file);
			FileUtils.writeByteArrayToFile(fl, storedCert.getEncoded());
			
			System.out.println("Certificate written to file " + fl.getAbsolutePath());
		}
		catch (Exception e)
		{
			e.printStackTrace();
			System.err.println("Failed to export certificate: " + e.getMessage());
		}		
		
	}
	
	
	@Command(name = "UpdateKeyPairCert", usage = UPDATE_PUB_KEY_CERT)
	public void updateKeyPairCert(String[] args)
	{
		final String certFileName = StringArrayUtil.getRequiredValue(args, 0);
		final String keyName = StringArrayUtil.getRequiredValue(args, 1);
		
		final File certFile = new File(certFileName);
		if (!certFile.exists())
		{
			System.out.println("Certificate file " + certFile.getAbsolutePath() + " could not be found.");
			return;
		}
		
		try
		{
			final KeyStore ks = mgr.getKS();
		
			if (!ks.containsAlias(keyName))
			{
				System.out.println("Entry with key name " + keyName + " does not exist.");
				return;
			}
			
			final X509Certificate storedCert = (X509Certificate)ks.getCertificate(keyName);
			if (storedCert == null)
			{
				System.out.println("Key name " + keyName + " does not contain a certificate that can be updated.  This key may not be a key pair.");
				return;
			}
			
			// import the certificate
			final X509Certificate importCert = (X509Certificate)CertificateFactory.getInstance("X.509").generateCertificate(FileUtils.openInputStream(certFile));
			
			// make sure the public keys match... the is necessary because the private key associated with the public key must be a valid key pair
			if (!importCert.getPublicKey().equals(storedCert.getPublicKey()))
			{
				System.out.println("Imported public key does not match the stored public key");
				return;				
			}
			
			// update the public key
			
			final PrivateKey privKey = (PrivateKey)ks.getKey(keyName, "".toCharArray());
			ks.setKeyEntry(keyName, privKey, "".toCharArray(), new X509Certificate[] {importCert});
			
			System.out.println("Certificate updated.");
			
		}
		catch (Exception e)
		{
			System.err.println("Failed to update certificate: " + e.getMessage());
		}
	}
	
	@Command(name = "testOAEP", usage = TEST_OAEP_ENC_DEC)
    public void oaepTest(String[] args)
	{
		final String privKeyAlias = StringArrayUtil.getRequiredValue(args, 0);
		//final int size = Integer.parseInt(StringArrayUtil.getRequiredValue(args, 1));
		final String file = StringArrayUtil.getRequiredValue(args, 1);
		//final String p12File = StringArrayUtil.getOptionalValue(args, 2, "");
		
		try
		{
			//byte[] newData = new byte[size];
			
			// get the p12 data if requested
			/*
			if (StringUtils.isNotEmpty(p12File))
			{
				final KeyStore store = KeyStore.getInstance("pkcs12");
				store.load(FileUtils.openInputStream(new File(p12File)), "".toCharArray());
				final String alias = store.aliases().nextElement();
				p12Entry = (PrivateKey)store.getKey(alias, "".toCharArray());
			}
			*/
			// load the data

			byte[] data = FileUtils.readFileToByteArray(new File(file));
			if (data == null || data.length == 0)
			{
				System.out.println("Invalid file " + file);
				return;
			}

			

			final KeyStore ks = mgr.getKS();
			
			if (!ks.containsAlias(privKeyAlias))
			{
				System.out.println("Private key with name " + privKeyAlias + " does not exist.");
				return;
			}
			
			final PrivateKey privKey = (PrivateKey)ks.getKey(privKeyAlias, "".toCharArray());
			if (privKey == null)
			{
				System.out.println("Key name " + privKeyAlias + " does not contain a private key");
				return;
			}
			
			/// Encrypt some data
			/*
		    Cipher cipher = Cipher.getInstance("RSA/None/OAEPWithSHA1AndMGF1Padding", ks.getProvider().getName());   
		    cipher.init(Cipher.ENCRYPT_MODE, pubCert);  
		    
		    for (int i = 0; i < newData.length; ++ i)
		    	newData[i] = (byte)i;
		    byte[] encData =  cipher.doFinal(newData);
			*/
		    
		    // now Decrypt it
		    Cipher cipher = Cipher.getInstance("RSA/None/OAEPWithSHA1AndMGF1Padding", ks.getProvider().getName());
			
		    cipher.init(Cipher.DECRYPT_MODE, privKey);
            cipher.doFinal(data);
            
            //Key key = new SecretKeySpec(keyData, alg);
            System.out.println("OAEP decryption successfull");
			
		}
		catch (Exception e)
		{
			e.printStackTrace();
			System.err.println("Test failed: " + e.getMessage());
		}
	}
	
	@Command(name = "ImportP12File", usage = IMPORT_P12_FILE)
	public void importPrivateKeyFile(String[] args)
	{
		if (!(mgr instanceof WrappableKeyProtectionManager))
		{
			System.out.println("Key store manager does not support wrapping.");
			return;
		}
		
		final String fileName = StringArrayUtil.getRequiredValue(args, 0);
		final String entryName = StringArrayUtil.getRequiredValue(args, 1);
		final String keyStorePass = StringArrayUtil.getOptionalValue(args, 2, "");
		final String privKeyPass = StringArrayUtil.getOptionalValue(args, 3, "");
		
		try
		{	
			final KeyStore pkcs11Store = mgr.getKS();
			
			final String providerName = pkcs11Store.getProvider().getName();
			
			System.out.println("Provider Name: " + providerName);
			
			final KeyStore store = KeyStore.getInstance("pkcs12");
			store.load(FileUtils.openInputStream(new File(fileName)), keyStorePass.toCharArray());
			// there should only be on entry
			final String alias = store.aliases().nextElement();
			final PrivateKey entry = (PrivateKey)store.getKey(alias, privKeyPass.toCharArray());
			final X509Certificate cert = (X509Certificate)store.getCertificate(alias);
			
	        mgr.getKS().setKeyEntry(entryName, entry, "".toCharArray(), new X509Certificate[] {cert});
	        
	        System.out.println("Import " + fileName + " as entry " + entryName);
			
		}
		catch (Exception e)
		{
			e.printStackTrace();
		}
		
	}
	
	//@Command(name = "ImportP12FileForTempKey", usage = IMPORT_P12_FILE_FOR_TEMP_KEY)
	public void importPrivateKeyFileForTempKey(String[] args)
	{
		
		if (!(mgr instanceof WrappableKeyProtectionManager))
		{
			System.out.println("Key store manager does not support wrapping.");
			return;
		}
		
		final WrappableKeyProtectionManager wrapMgr = (WrappableKeyProtectionManager)mgr;
		
		final String fileName = StringArrayUtil.getRequiredValue(args, 0);
		final String keyStorePass = StringArrayUtil.getOptionalValue(args, 1, "");
		final String privKeyPass = StringArrayUtil.getOptionalValue(args, 2, "");
		
		try
		{	
			final KeyStore pkcs11Store = mgr.getKS();
			
			final String providerName = pkcs11Store.getProvider().getName();
			
			System.out.println("Provider Name: " + providerName);
			
			/*
			 * 1. Create an AES128 secret key on the HSM that will be used to 
			 * encrypt and decrypt private key data.  Use the PrivKeyProtKey entry to store it
			 */
			final KeyGenerator keyGen = KeyGenerator.getInstance("AES", providerName);
			keyGen.init(128); 
			final SecretKey keyStoreSecretKey = keyGen.generateKey();
			
			/*
			 * 2. Get an existing private key that was generated and is stored in a p12 file.  
			 * For real operations, the private key may be generated on an HSM and exported in wrapped format for
			 * storage in a database.  For this test, we'll just use an existing private key in a p12 file and 
			 * wrap it on the HSM.
			 */
			final KeyStore store = KeyStore.getInstance("pkcs12");
			store.load(FileUtils.openInputStream(new File(fileName)), keyStorePass.toCharArray());
			// there should only be on entry
			final String alias = store.aliases().nextElement();
			final PrivateKey entry = (PrivateKey)store.getKey(alias, privKeyPass.toCharArray());
			
			/*
			 * 3. "Wrap" the private using secret key and AES128 encryption and write it to a file.  The encryption is done
			 * on the HSM so the secret key never leaves the HSM token.  We aren't actually "wrapping" the private key because
			 * it's not on the HSM.  Using "encrypt" instead.
			 */
			/*
			final Cipher wrapCipher = Cipher.getInstance("AES/CBC/PKCS5Padding", providerName);
			wrapCipher.init(Cipher.WRAP_MODE, keyStoreSecretKey, iv);
			byte[] wrappedKey = wrapCipher.wrap(entry);
			*/
			byte[] wrappedKey = wrapMgr.wrapWithSecretKey(keyStoreSecretKey, entry);
			
			/*
			 * 4. Now we have a wrap key in a file.  Let's install it into the token using the 
			 * secret key on the HSM.  This should return us with a private key object, but we should
			 * not be able to get access to the actual unencrypted key data.
			 */
			byte[] encryptedKey = wrappedKey;
			/*
			final Cipher unwrapCipher = Cipher.getInstance("AES/CBC/PKCS5Padding", providerName);
			unwrapCipher.init(Cipher.UNWRAP_MODE, keyStoreSecretKey, iv);
			@SuppressWarnings("unused")
			final PrivateKey securedPrivateKey = (PrivateKey)unwrapCipher.unwrap(encryptedKey, "RSA", Cipher.PRIVATE_KEY);
			*/
			@SuppressWarnings("unused")
			final PrivateKey securedPrivateKey = (PrivateKey)wrapMgr.unwrapWithSecretKey(keyStoreSecretKey, encryptedKey, "RSA", Cipher.PRIVATE_KEY);
			System.out.println("Successfully created an unwrapped private key");

		}
		catch (Exception e)
		{
			e.printStackTrace();
		}
	}
	
	protected class SigTestThread implements Runnable
	{
		protected final byte[] digest;
		protected final int numSigs;
		protected final PrivateKey privKey;
		protected final Provider prov;
		
		public SigTestThread(int numSigs, byte[] digest, PrivateKey privKey, Provider prov)
		{
			this.numSigs = numSigs;
			this.digest = digest;
			this.privKey = privKey;
			this.prov = prov;
		}
		
		public void run()
		{

			
			for (int idx = 0; idx < numSigs; ++idx)
			{

				try
				{	
					// now create the signature
					Signature rsaSig = Signature.getInstance("SHA256withRSA", prov);
					rsaSig.initSign(privKey);
					rsaSig.update(digest);
					rsaSig.sign();
					
					if (idx % 25 == 0)
					{
						System.out.println("Thread progress: " + Thread.currentThread().getName() + " performed " + idx + " signatures");
					}
				}
				catch (Exception e)
				{
					System.out.println("Error creating signature.");
				}
			}
		}
	}
	
	protected class InfiniteRead implements Runnable
	{
		protected boolean isRunning = true; 
		
		public void run()
		{
			while (isRunning())
			{
				System.out.println("Infinite read... press return to exit.");
				listCerts(null);
				try
				{
					Thread.sleep(2000);
				}
				catch (Exception e)
				{
					
				}
			}
		}
		
		public synchronized boolean isRunning()
		{
			return isRunning;
		}
		
		public synchronized void stopRunning()
		{
			isRunning = false;
		}
	}
}