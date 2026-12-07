package org.endeavourhealth.sftpreader.implementations.medicus;

import org.bouncycastle.bcpg.ArmoredOutputStream;
import org.bouncycastle.bcpg.HashAlgorithmTags;
import org.bouncycastle.jce.provider.BouncyCastleProvider;
import org.bouncycastle.openpgp.*;
import org.bouncycastle.openpgp.operator.PGPDigestCalculator;
import org.bouncycastle.openpgp.operator.jcajce.*;
import org.endeavourhealth.common.utility.JsonSerializer;
import org.endeavourhealth.sftpreader.implementations.ImplementationActivator;
import org.endeavourhealth.sftpreader.implementations.SftpFilenameParser;
import org.endeavourhealth.sftpreader.implementations.SftpNotificationCreator;
import org.endeavourhealth.sftpreader.model.DataLayerI;
import org.endeavourhealth.sftpreader.model.db.*;
import org.endeavourhealth.sftpreader.model.exceptions.SftpValidationException;
import org.endeavourhealth.sftpreader.utilities.ExchangePayloadFile;
import org.endeavourhealth.sftpreader.utilities.RemoteFile;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.OutputStream;
import java.lang.reflect.Proxy;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.SecureRandom;
import java.security.Security;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.*;
import java.util.stream.Collectors;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The MEDICUSCSV SFTP Reader implementation on real files (file-system storage): file names, unzip
 * (plain, .b64 and .gpg), validation, split per practice, bulk detection and the notification payload.
 * Not covered: the SFTP download itself, the SFTP Reader DB and the Messaging API.
 */
class MedicusSftpReaderTest {

    private static final String BATCH = "2026-01-15";
    private static final String PATIENT_CSV = "id,nhs_number\np1,9990000018\n";
    private static final String CODED_EMPTY = "change_type,id,care_record_id\n";

    // ------------------------------------------------------------ file names

    @Test
    void parsesRawZipNames() {
        MedicusFilenameParser.RawFile raw = MedicusFilenameParser.parseRawFileName("full-YGMYW-medicus-test-extract-2026-01-15.zip");
        assertNotNull(raw);
        assertTrue(raw.full);
        assertEquals("YGMYW", raw.odsCode);
        assertEquals("medicus-test-extract", raw.definitionName);
        assertEquals(LocalDate.of(2026, 1, 15), raw.date);
        assertEquals("", raw.encoding);

        raw = MedicusFilenameParser.parseRawFileName("/sftp/in/delta-a12345-nightly-2026-02-01.zip.GPG");
        assertFalse(raw.full);
        assertEquals("A12345", raw.odsCode);
        assertEquals(".gpg", raw.encoding);
        assertEquals(".b64", MedicusFilenameParser.parseRawFileName("delta-A12345-x-2026-02-01.zip.b64").encoding);

        assertNull(MedicusFilenameParser.parseRawFileName("YGMYW-patient.csv"));
        assertNull(MedicusFilenameParser.parseRawFileName("full-YGMYW-x-2026-13-45.zip"));
        assertNull(MedicusFilenameParser.parseRawFileName("weekly-YGMYW-x-2026-01-15.zip"));
    }

    @Test
    void parsesCsvNamesAndTheBatchFolder() {
        assertArrayEquals(new String[]{"YGMYW", "staff-professional-identifier"}, MedicusFilenameParser.parseCsvFileName("YGMYW-staff-professional-identifier.csv"));
        assertNull(MedicusFilenameParser.parseCsvFileName("YGMYW-patient.txt"));
        assertNull(MedicusFilenameParser.parseCsvFileName("../YGMYW-.csv"));
        assertEquals(LocalDate.of(2026, 1, 15), MedicusFilenameParser.findDateInParentFolders("s3://bucket/MEDICUS/2026-01-15/Split/YGMYW/YGMYW-patient.csv"));
        assertNull(MedicusFilenameParser.findDateInParentFolders("/data/YGMYW-patient.csv"));
    }

    @Test
    void filenameParserForRawAndSplitFiles() throws Exception {
        DbConfiguration c = configuration();
        SftpFilenameParser raw = ImplementationActivator.createFilenameParser(true,
                new RemoteFile("/in/full-YGMYW-medicus-test-extract-2026-01-15.zip.gpg", 10, LocalDateTime.now()), c);
        assertTrue(raw.isFilenameValid());
        assertEquals("2026-01-15", raw.generateBatchIdentifier());
        assertEquals(MedicusConstants.FILE_TYPE_EXTRACT, raw.generateFileTypeIdentifier());

        SftpFilenameParser split = ImplementationActivator.createFilenameParser(false,
                new RemoteFile("/shared/MEDICUS/2026-01-15/Split/YGMYW/YGMYW-coded-entry.csv", 10, LocalDateTime.now()), c);
        assertTrue(split.isFilenameValid());
        assertEquals("coded-entry", split.generateFileTypeIdentifier());
        assertEquals("2026-01-15", split.generateBatchIdentifier());

        //a raw file type the interface doesn't list is refused, as for the other publishers
        c.setInterfaceFileTypes(Collections.singletonList("Other"));
        assertFalse(ImplementationActivator.createFilenameParser(true,
                new RemoteFile("/in/full-YGMYW-x-2026-01-15.zip", 10, LocalDateTime.now()), c).isFilenameValid());
    }

    // ------------------------------------------------------------ unzip checks

    @Test
    void unzipRefusesEntriesForAnotherPracticeOrUnsafePaths(@TempDir Path tmp) {
        assertThrows(SftpValidationException.class, () -> MedicusHelper.unzipExtract(
                new ByteArrayInputStream(zip(Map.of("A12345-patient.csv", PATIENT_CSV))), tmp.resolve("a").toFile(), "YGMYW"));
        assertThrows(SftpValidationException.class, () -> MedicusHelper.unzipExtract(
                new ByteArrayInputStream(zip(Map.of("../YGMYW-patient.csv", PATIENT_CSV))), tmp.resolve("b").toFile(), "YGMYW"));
        assertThrows(SftpValidationException.class, () -> MedicusHelper.unzipExtract(
                new ByteArrayInputStream(zip(Map.of("readme.txt", "hi"))), tmp.resolve("c").toFile(), "YGMYW"));
        assertThrows(SftpValidationException.class, () -> MedicusHelper.unzipExtract(
                new ByteArrayInputStream(zip(Map.of())), tmp.resolve("d").toFile(), "YGMYW"));
    }

    @Test
    void refusesTwoExtractsForOnePracticeInABatch() {
        Batch batch = batch("full-YGMYW-x-2026-01-15.zip", "delta-YGMYW-x-2026-01-15.zip");
        assertThrows(SftpValidationException.class, () -> MedicusHelper.findZipsByOdsCode(batch));
        assertThrows(SftpValidationException.class, () -> MedicusHelper.findZipsByOdsCode(batch("notes.txt")));
    }

    // ------------------------------------------------------------ the whole batch

    @Test
    void processesABatchOfThreePractices(@TempDir Path tmp) throws Exception {
        Path shared = Files.createDirectories(tmp.resolve("shared"));
        Path batchDir = Files.createDirectories(shared.resolve("MEDICUS").resolve(BATCH));

        //practice 1: full, plain ZIP
        String full = "full-YGMYW-medicus-test-extract-2026-01-15.zip";
        Files.write(batchDir.resolve(full), zip(Map.of("YGMYW-patient.csv", PATIENT_CSV, "YGMYW-coded-entry.csv", "id,care_record_id\nc1,c1\n")));

        //practice 2: delta over MESH, base64, no patient rows
        String b64 = "delta-A12345-medicus-test-extract-2026-01-15.zip.b64";
        Files.write(batchDir.resolve(b64), Base64.getMimeEncoder().encode(zip(Map.of("A12345-coded-entry.csv", CODED_EMPTY, "A12345-site.csv", "change_type,id,name\nadded,s1,Main\n"))));

        //practice 3: delta, GPG encrypted to our key, not signed
        TestKeys keys = TestKeys.generate();
        String gpg = "delta-B99999-medicus-test-extract-2026-01-15.zip.gpg";
        Files.write(batchDir.resolve(gpg), keys.encrypt(zip(Map.of("B99999-patient.csv", "change_type,id\nupdated,p9\n"))));

        DbConfiguration c = configuration().setPgpConfiguration(new DbConfigurationPgp()
                .setPgpRecipientPrivateKey(keys.armouredSecretKey)
                .setPgpRecipientPrivateKeyPassword(TestKeys.PASSWORD));
        DbInstanceEds eds = new DbInstanceEds().setTempDirectory(tmp.resolve("temp").toString()).setSharedStoragePath(shared.toString());
        Batch batch = batch(full, b64, gpg);

        new MedicusBatchUnzipperDecrypter().unzipAndDecrypt(batch, eds, c, null);
        assertTrue(new MedicusBatchValidator().validateBatch(batch, null, eds, c, null));

        List<BatchSplit> splits = new MedicusBatchSplitter().splitBatch(batch, null, null, eds, c);
        assertEquals(List.of("A12345", "B99999", "YGMYW"), splits.stream().map(BatchSplit::getOrganisationId).collect(Collectors.toList()));
        for (BatchSplit s : splits) {
            assertEquals(BATCH + File.separator + "Split" + File.separator + s.getOrganisationId(), s.getLocalRelativePath());
        }

        Path split = batchDir.resolve("Split");
        assertEquals(PATIENT_CSV, Files.readString(split.resolve("YGMYW").resolve("YGMYW-patient.csv")));
        assertEquals("change_type,id\nupdated,p9\n", Files.readString(split.resolve("B99999").resolve("B99999-patient.csv")));
        assertTrue(Files.exists(split.resolve("A12345").resolve("A12345-site.csv")));

        //the decoded ZIPs don't stay in temp
        assertFalse(Files.exists(tmp.resolve("temp").resolve("MEDICUS").resolve(BATCH).resolve("full-YGMYW-medicus-test-extract-2026-01-15.zip")));
        assertFalse(Files.exists(tmp.resolve("temp").resolve("MEDICUS").resolve(BATCH).resolve("delta-B99999-medicus-test-extract-2026-01-15.zip")));

        MedicusBulkDetector bulk = new MedicusBulkDetector();
        Map<String, BatchSplit> byOds = splits.stream().collect(Collectors.toMap(BatchSplit::getOrganisationId, s -> s));
        assertTrue(bulk.isBulkExtract(batch, byOds.get("YGMYW"), null, eds, c));
        assertFalse(bulk.isBulkExtract(batch, byOds.get("A12345"), null, eds, c));
        assertTrue(bulk.hasPatientData(batch, byOds.get("YGMYW"), null, eds, c));
        assertFalse(bulk.hasPatientData(batch, byOds.get("A12345"), null, eds, c)); //coded-entry has only a header
        assertTrue(bulk.hasPatientData(batch, byOds.get("B99999"), null, eds, c));

        //the exchange body: the practice's CSVs, typed by table
        SftpNotificationCreator.PayloadWrapper payload = new MedicusNotificationCreator()
                .createNotificationMessage("YGMYW", noPreviousNotifications(), eds, c, byOds.get("YGMYW"));
        ExchangePayloadFile[] files = JsonSerializer.deserialize(payload.getPayload(), ExchangePayloadFile[].class);
        Map<String, String> typeByPath = Arrays.stream(files).collect(Collectors.toMap(f -> f.getPath().replace('\\', '/'), ExchangePayloadFile::getType));
        assertEquals(Map.of("MEDICUS/2026-01-15/Split/YGMYW/YGMYW-patient.csv", "patient",
                "MEDICUS/2026-01-15/Split/YGMYW/YGMYW-coded-entry.csv", "coded-entry"), typeByPath);

        assertEquals(java.sql.Timestamp.valueOf(LocalDate.of(2026, 1, 15).atStartOfDay()),
                new MedicusDateDetector().detectExtractDate(batch, null, eds, c));
    }

    @Test
    void gpgWithoutPgpConfigurationFails(@TempDir Path tmp) throws Exception {
        Path shared = Files.createDirectories(tmp.resolve("shared"));
        Path batchDir = Files.createDirectories(shared.resolve("MEDICUS").resolve(BATCH));
        String gpg = "delta-B99999-x-2026-01-15.zip.gpg";
        Files.write(batchDir.resolve(gpg), new byte[]{1, 2, 3});
        DbInstanceEds eds = new DbInstanceEds().setTempDirectory(tmp.resolve("temp").toString()).setSharedStoragePath(shared.toString());
        assertThrows(SftpValidationException.class,
                () -> new MedicusBatchUnzipperDecrypter().unzipAndDecrypt(batch(gpg), eds, configuration(), null));
    }

    @Test
    void sequencesByRunDateThenBatchId() throws Exception {
        Batch a = new Batch().setBatchId(5).setBatchIdentifier("2026-01-16");
        Batch b = new Batch().setBatchId(7).setBatchIdentifier("2026-01-15");
        Batch c = new Batch().setBatchId(6).setBatchIdentifier("2026-01-15");
        Map<Batch, Integer> seq = new MedicusBatchSequencer().determineBatchSequenceNumbers(List.of(a, b, c), 10, null);
        assertEquals(10, seq.get(c));
        assertEquals(11, seq.get(b));
        assertEquals(12, seq.get(a));
    }

    // ------------------------------------------------------------ helpers

    private static DbConfiguration configuration() {
        return new DbConfiguration()
                .setConfigurationId("MEDICUS")
                .setSoftwareContentType("MEDICUSCSV")
                .setSoftwareVersion("1")
                .setLocalRootPath("MEDICUS")
                .setInterfaceFileTypes(new ArrayList<>(List.of(MedicusConstants.FILE_TYPE_EXTRACT)));
    }

    private static Batch batch(String... files) {
        Batch b = new Batch().setBatchId(1).setBatchIdentifier(BATCH).setLocalRelativePath(BATCH);
        for (String f : files) {
            b.addBatchFile(new BatchFile().setFilename(f).setFileTypeIdentifier(MedicusConstants.FILE_TYPE_EXTRACT));
        }
        return b;
    }

    private static byte[] zip(Map<String, String> entries) throws Exception {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (ZipOutputStream zos = new ZipOutputStream(bytes)) {
            for (Map.Entry<String, String> e : new TreeMap<>(entries).entrySet()) {
                zos.putNextEntry(new ZipEntry(e.getKey()));
                zos.write(e.getValue().getBytes(StandardCharsets.UTF_8));
                zos.closeEntry();
            }
        }
        return bytes.toByteArray();
    }

    private static DataLayerI noPreviousNotifications() {
        return (DataLayerI) Proxy.newProxyInstance(DataLayerI.class.getClassLoader(), new Class<?>[]{DataLayerI.class},
                (proxy, method, args) -> {
                    if (method.getName().equals("getNotifiedMessages")) {
                        return Collections.emptyList();
                    }
                    throw new UnsupportedOperationException(method.getName());
                });
    }

    /** a throwaway RSA key pair, as Medicus would encrypt to our public key */
    static class TestKeys {
        static final String PASSWORD = "test-only";
        final String armouredSecretKey;
        final PGPPublicKey publicKey;

        private TestKeys(String armouredSecretKey, PGPPublicKey publicKey) {
            this.armouredSecretKey = armouredSecretKey;
            this.publicKey = publicKey;
        }

        static TestKeys generate() throws Exception {
            Security.addProvider(new BouncyCastleProvider());
            KeyPairGenerator kpg = KeyPairGenerator.getInstance("RSA", "BC");
            kpg.initialize(2048);
            KeyPair kp = kpg.generateKeyPair();
            PGPKeyPair pgpKeyPair = new JcaPGPKeyPair(PGPPublicKey.RSA_GENERAL, kp, new Date());
            PGPDigestCalculator sha1 = new JcaPGPDigestCalculatorProviderBuilder().build().get(HashAlgorithmTags.SHA1);
            PGPSecretKey secret = new PGPSecretKey(PGPSignature.DEFAULT_CERTIFICATION, pgpKeyPair, "medicus-test", sha1, null, null,
                    new JcaPGPContentSignerBuilder(pgpKeyPair.getPublicKey().getAlgorithm(), HashAlgorithmTags.SHA256),
                    new JcePBESecretKeyEncryptorBuilder(PGPEncryptedData.AES_256, sha1).setProvider("BC").build(PASSWORD.toCharArray()));

            ByteArrayOutputStream out = new ByteArrayOutputStream();
            try (ArmoredOutputStream armoured = new ArmoredOutputStream(out)) {
                secret.encode(armoured);
            }
            return new TestKeys(out.toString(StandardCharsets.US_ASCII), secret.getPublicKey());
        }

        byte[] encrypt(byte[] data) throws Exception {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            PGPEncryptedDataGenerator gen = new PGPEncryptedDataGenerator(new JcePGPDataEncryptorBuilder(PGPEncryptedData.AES_256)
                    .setWithIntegrityPacket(true).setSecureRandom(new SecureRandom()).setProvider("BC"));
            gen.addMethod(new JcePublicKeyKeyEncryptionMethodGenerator(publicKey).setProvider("BC"));
            try (OutputStream encrypted = gen.open(out, new byte[1 << 16])) {
                PGPLiteralDataGenerator literal = new PGPLiteralDataGenerator();
                try (OutputStream literalOut = literal.open(encrypted, PGPLiteralData.BINARY, "extract.zip", data.length, new Date())) {
                    literalOut.write(data);
                }
            }
            return out.toByteArray();
        }
    }
}
