package org.endeavourhealth.sftpreader.implementations.medicus;

import org.apache.commons.io.FilenameUtils;
import org.endeavourhealth.common.utility.FileHelper;
import org.endeavourhealth.sftpreader.implementations.SftpBatchUnzipperDecrypter;
import org.endeavourhealth.sftpreader.model.DataLayerI;
import org.endeavourhealth.sftpreader.model.db.*;
import org.endeavourhealth.sftpreader.model.exceptions.SftpValidationException;
import org.endeavourhealth.sftpreader.utilities.PgpUtil;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.File;
import java.io.FileInputStream;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.Base64;
import java.util.List;

/**
 * For each practice ZIP in the batch: copy it from storage to temp, GPG-decrypt (.gpg, with the
 * configuration's PGP keys) or base64-decode (.b64, MESH) it, then unzip into
 * {temp batch dir}/Unzipped/{ODS}. The decoded ZIP is deleted once unzipped (an initial extract can be ~5 GB).
 */
public class MedicusBatchUnzipperDecrypter extends SftpBatchUnzipperDecrypter {

    private static final Logger LOG = LoggerFactory.getLogger(MedicusBatchUnzipperDecrypter.class);

    @Override
    public void unzipAndDecrypt(Batch batch, DbInstanceEds instanceConfiguration, DbConfiguration dbConfiguration, DataLayerI db) throws Exception {

        String tempDir = MedicusHelper.getTempBatchDir(instanceConfiguration, dbConfiguration, batch);
        String storageDir = MedicusHelper.getStorageBatchDir(instanceConfiguration, dbConfiguration, batch);
        FileHelper.createDirectoryIfNotExists(tempDir);

        //also checks there's one ZIP per practice
        MedicusHelper.findZipsByOdsCode(batch);

        for (BatchFile batchFile : batch.getBatchFiles()) {
            String fileName = batchFile.getFilename();
            MedicusFilenameParser.RawFile raw = MedicusFilenameParser.parseRawFileName(fileName);

            String sourceFile = FilenameUtils.concat(storageDir, fileName);
            String zipName = raw.encoding.isEmpty() ? fileName : fileName.substring(0, fileName.length() - raw.encoding.length());
            File tempZip = new File(tempDir, zipName);

            try (InputStream in = FileHelper.readFileFromSharedStorage(sourceFile)) {
                if (raw.encoding.equals(".gpg")) {
                    DbConfigurationPgp pgp = dbConfiguration.getPgpConfiguration();
                    if (pgp == null) {
                        throw new SftpValidationException("Medicus file " + fileName + " is GPG encrypted but configuration "
                                + dbConfiguration.getConfigurationId() + " has no configuration_pgp row");
                    }
                    String senderKey = pgp.getPgpSenderPublicKey() == null ? "" : pgp.getPgpSenderPublicKey(); //only used if the file is signed
                    LOG.info("Decrypting " + fileName + " to " + tempZip);
                    PgpUtil.decryptAndVerify(in, tempZip.getPath(), pgp.getPgpRecipientPrivateKey(), pgp.getPgpRecipientPrivateKeyPassword(), senderKey);

                } else if (raw.encoding.equals(".b64")) {
                    LOG.info("Base64-decoding " + fileName + " to " + tempZip);
                    Files.copy(Base64.getMimeDecoder().wrap(in), tempZip.toPath(), StandardCopyOption.REPLACE_EXISTING);

                } else {
                    Files.copy(in, tempZip.toPath(), StandardCopyOption.REPLACE_EXISTING);
                }
            }

            File unzippedDir = MedicusHelper.getUnzippedDir(tempDir, raw.odsCode);
            FileHelper.deleteRecursiveIfExists(unzippedDir);
            try (InputStream zipIn = new FileInputStream(tempZip)) {
                List<String> names = MedicusHelper.unzipExtract(zipIn, unzippedDir, raw.odsCode);
                LOG.info("Unzipped " + names.size() + " files from " + zipName);
            }
            Files.deleteIfExists(tempZip.toPath());
        }
    }
}
