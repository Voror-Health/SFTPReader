package org.endeavourhealth.sftpreader.implementations.medicus;

import org.apache.commons.io.FilenameUtils;
import org.endeavourhealth.common.utility.FileHelper;
import org.endeavourhealth.sftpreader.implementations.SftpBatchSplitter;
import org.endeavourhealth.sftpreader.model.DataLayerI;
import org.endeavourhealth.sftpreader.model.db.*;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.File;
import java.util.ArrayList;
import java.util.List;

/**
 * The ZIPs are already one per practice, so there is nothing to split by column: each practice's
 * unzipped CSVs are copied to {batch}/Split/{ODS}/ in permanent storage, one batch split per practice.
 */
public class MedicusBatchSplitter extends SftpBatchSplitter {

    private static final Logger LOG = LoggerFactory.getLogger(MedicusBatchSplitter.class);

    @Override
    public List<BatchSplit> splitBatch(Batch batch, Batch lastCompleteBatch, DataLayerI db,
                                       DbInstanceEds instanceConfiguration, DbConfiguration dbConfiguration) throws Exception {

        String tempDir = MedicusHelper.getTempBatchDir(instanceConfiguration, dbConfiguration, batch);
        String storageDir = MedicusHelper.getStorageBatchDir(instanceConfiguration, dbConfiguration, batch);

        List<BatchSplit> ret = new ArrayList<>();
        for (String odsCode : MedicusHelper.findZipsByOdsCode(batch).keySet()) {

            File unzippedDir = MedicusHelper.getUnzippedDir(tempDir, odsCode);
            File[] files = unzippedDir.listFiles();
            if (files == null) {
                throw new Exception("Medicus files for " + odsCode + " not found in " + unzippedDir + " (not unzipped?)");
            }

            String splitRelativePath = FileHelper.concatFilePath(batch.getLocalRelativePath(), MedicusConstants.SPLIT_FOLDER, odsCode);
            String splitStorageDir = FilenameUtils.concat(FilenameUtils.concat(storageDir, MedicusConstants.SPLIT_FOLDER), odsCode);

            LOG.trace("Copying " + files.length + " Medicus files for " + odsCode + " to " + splitStorageDir);
            for (File f : files) {
                FileHelper.writeFileToSharedStorage(FilenameUtils.concat(splitStorageDir, f.getName()), f);
            }

            BatchSplit split = new BatchSplit();
            split.setBatchId(batch.getBatchId());
            split.setLocalRelativePath(splitRelativePath);
            split.setOrganisationId(odsCode); //the Medicus file names carry the ODS code
            ret.add(split);
        }
        return ret;
    }
}
