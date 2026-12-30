package org.nhindirect.common.crypto.tools.commands;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.io.FileReader;
import java.lang.reflect.Proxy;
import java.math.BigInteger;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.KeyStore;
import java.security.PrivateKey;
import java.security.cert.X509Certificate;
import java.util.Date;

import org.bouncycastle.asn1.ASN1ObjectIdentifier;
import org.bouncycastle.asn1.x500.X500Name;
import org.bouncycastle.asn1.x509.PrivateKeyPossessionStatement;
import org.bouncycastle.cert.jcajce.JcaX509CertificateConverter;
import org.bouncycastle.cert.jcajce.JcaX509v3CertificateBuilder;
import org.bouncycastle.openssl.PEMParser;
import org.bouncycastle.operator.jcajce.JcaContentSignerBuilder;
import org.bouncycastle.operator.jcajce.JcaContentVerifierProviderBuilder;
import org.bouncycastle.pkcs.PKCS10CertificationRequest;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.nhindirect.common.crypto.MutableKeyStoreProtectionManager;

/** Uses an in memory BouncyCastle key store in place of an HSM. */
public class PKCS11Commands_createCSRTest
{
	private static final String[] ALIASES = {"csrTestSign", "csrTestKem"};
	
	private KeyStore ks;
	
	private PKCS11Commands commands;
	
	@BeforeEach
	public void setUp() throws Exception
	{
		commands = new PKCS11Commands((MutableKeyStoreProtectionManager)Proxy.newProxyInstance(getClass().getClassLoader(), 
				new Class<?>[] {MutableKeyStoreProtectionManager.class}, (proxy, method, args) -> method.getName().equals("getKS") ? ks : null));
		
		ks = KeyStore.getInstance("PKCS12", "BC");
		ks.load(null, null);
		cleanUp();
	}
	
	@AfterEach
	public void cleanUp()
	{
		for (String alias : ALIASES)
			new File(alias + "-CSR.pem").delete();
	}
	
	private PKCS10CertificationRequest createCSR(String... args) throws Exception
	{
		commands.createCSR(args);
		
		final File file = new File(args[0] + "-CSR.pem");
		if (!file.exists())
			return null;
		
		try (PEMParser parser = new PEMParser(new FileReader(file)))
		{
			return (PKCS10CertificationRequest)parser.readObject();
		}
	}
	
	/* replaces the placeholder certificate with one issued by a test CA */
	private X509Certificate issueCert(String alias) throws Exception
	{
		final KeyPair ca = KeyPairGenerator.getInstance("RSA", "BC").generateKeyPair();
		final X509Certificate cert = new JcaX509CertificateConverter().setProvider("BC").getCertificate(
				new JcaX509v3CertificateBuilder(new X500Name("CN=Test CA"), BigInteger.TEN, new Date(), new Date(System.currentTimeMillis() + 86400000L),
						new X500Name("CN=test@test.com"), ks.getCertificate(alias).getPublicKey())
				.build(new JcaContentSignerBuilder("SHA256withRSA").setProvider("BC").build(ca.getPrivate())));
		
		ks.setKeyEntry(alias, (PrivateKey)ks.getKey(alias, "".toCharArray()), "".toCharArray(), new X509Certificate[] {cert});
		return cert;
	}
	
	private static boolean signedBy(PKCS10CertificationRequest request, java.security.cert.Certificate cert) throws Exception
	{
		return request.isSignatureValid(new JcaContentVerifierProviderBuilder().setProvider("BC").build(cert.getPublicKey()));
	}
	
	@Test
	public void testCreateCSR_rsaAndMlDsa_assertSelfSigned() throws Exception
	{
		for (String algorithm : new String[] {"RSA", "ML-DSA"})
		{
			commands.createKeyPair(new String[] {ALIASES[0], algorithm});
			final PKCS10CertificationRequest request = createCSR(ALIASES[0], "test@test.com", "test@test.com", "DigitalSignature");
			
			assertTrue(signedBy(request, ks.getCertificate(ALIASES[0])));
			cleanUp();
		}
	}
	
	@Test
	public void testCreateCSR_mlKem_assertStatementOfPossession() throws Exception
	{
		for (String signingAlgorithm : new String[] {"ML-DSA", "RSA"})
		{
			commands.createKeyPair(new String[] {ALIASES[0], signingAlgorithm});
			commands.createKeyPair(new String[] {ALIASES[1], "ML-KEM"});
			final X509Certificate signingCert = issueCert(ALIASES[0]);
			
			final PKCS10CertificationRequest request = createCSR(ALIASES[1], "test@test.com", "test@test.com", "KeyEncipherment", "signingKey=" + ALIASES[0]);
			
			assertTrue(signedBy(request, signingCert));
			assertArrayEquals(ks.getCertificate(ALIASES[1]).getPublicKey().getEncoded(), request.getSubjectPublicKeyInfo().getEncoded());
			
			final PrivateKeyPossessionStatement statement = PrivateKeyPossessionStatement.getInstance(
					request.getAttributes(new ASN1ObjectIdentifier("1.3.6.1.4.1.22112.2.1"))[0].getAttrValues().getObjectAt(0));
			assertEquals(BigInteger.TEN, statement.getSigner().getCertificateSerialNumber().getValue());
			assertArrayEquals(signingCert.getEncoded(), statement.getCert().getEncoded());
			cleanUp();
		}
	}
	
	@Test
	public void testCreateCSR_invalidRequests_assertNoFile() throws Exception
	{
		commands.createKeyPair(new String[] {ALIASES[0], "ML-DSA"});
		commands.createKeyPair(new String[] {ALIASES[1], "ML-KEM"});
		
		// no signing key, a signing key without an issued certificate, and key usages the algorithm does not allow
		assertFalse(createCSR(ALIASES[1], "a", "a@test.com", "KeyEncipherment") != null);
		assertFalse(createCSR(ALIASES[1], "a", "a@test.com", "KeyEncipherment", "signingKey=" + ALIASES[0]) != null);
		assertFalse(createCSR(ALIASES[1], "a", "a@test.com", "DualUse", "signingKey=" + ALIASES[0]) != null);
		assertFalse(createCSR(ALIASES[0], "a", "a@test.com", "KeyEncipherment") != null);
	}
}
