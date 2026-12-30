package org.nhindirect.common.crypto.tools.commands;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import java.lang.reflect.Proxy;
import java.security.KeyStore;
import java.security.cert.X509Certificate;
import java.security.interfaces.RSAPublicKey;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.nhindirect.common.crypto.MutableKeyStoreProtectionManager;

/** Uses an in memory BouncyCastle key store in place of an HSM. */
public class PKCS11Commands_createKeyPairTest
{
	private KeyStore ks;
	
	private PKCS11Commands commands;
	
	@BeforeEach
	public void setUp() throws Exception
	{
		// loading the class registers the BouncyCastle provider
		commands = new PKCS11Commands((MutableKeyStoreProtectionManager)Proxy.newProxyInstance(getClass().getClassLoader(), 
				new Class<?>[] {MutableKeyStoreProtectionManager.class}, (proxy, method, args) -> method.getName().equals("getKS") ? ks : null));
		
		ks = KeyStore.getInstance("PKCS12", "BC");
		ks.load(null, null);
	}
	
	private String create(String... args) throws Exception
	{
		commands.createKeyPair(args);
		
		final X509Certificate cert = (X509Certificate)ks.getCertificate(args[0]);
		if (cert == null)
			return null;
		
		assertNotNull(ks.getKey(args[0], "".toCharArray()));
		return cert.getPublicKey().getAlgorithm();
	}
	
	@Test
	public void testCreateKeyPair_noAlgorithm_assertRSA() throws Exception
	{
		assertEquals("RSA", create("default"));
		assertEquals(2048, ((RSAPublicKey)ks.getCertificate("default").getPublicKey()).getModulus().bitLength());
		assertEquals("RSA", create("sized", "3072"));
		assertEquals(3072, ((RSAPublicKey)ks.getCertificate("sized").getPublicKey()).getModulus().bitLength());
	}
	
	@Test
	public void testCreateKeyPair_mlDsa_assertParameterSet() throws Exception
	{
		assertEquals("ML-DSA-65", create("default", "ML-DSA"));
		assertEquals("ML-DSA-44", create("small", "44", "ML-DSA"));
		assertEquals("ML-DSA-87", create("large", "87", "ml-dsa"));
	}
	
	@Test
	public void testCreateKeyPair_mlKem_assertParameterSet() throws Exception
	{
		assertEquals("ML-KEM-768", create("default", "ML-KEM"));
		assertEquals("ML-KEM-512", create("small", "512", "ML-KEM"));
		assertEquals("ML-KEM-1024", create("large", "1024", "ml-kem"));
	}
	
	@Test
	public void testCreateKeyPair_badSizeOrAlgorithm_assertNothingStored() throws Exception
	{
		assertEquals(null, create("a", "2048", "ML-DSA"));
		assertEquals(null, create("b", "65", "ML-KEM"));
		assertEquals(null, create("c", "256", "EC"));
	}
}
