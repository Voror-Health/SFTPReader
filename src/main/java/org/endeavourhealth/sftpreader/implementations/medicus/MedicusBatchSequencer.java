package org.endeavourhealth.sftpreader.implementations.medicus;

import org.endeavourhealth.sftpreader.implementations.SftpBatchSequencer;
import org.endeavourhealth.sftpreader.model.db.Batch;

import java.util.*;
import java.util.stream.Collectors;

/**
 * batches in run-date order (several batches can share a date when a practice's ZIP arrives late;
 * those keep their insert order)
 */
public class MedicusBatchSequencer extends SftpBatchSequencer {

    @Override
    public Map<Batch, Integer> determineBatchSequenceNumbers(List<Batch> incompleteBatches, int nextSequenceNumber, Batch lastCompleteBatch) {
        Map<Batch, Integer> ret = new HashMap<>();
        List<Batch> ordered = incompleteBatches
                .stream()
                .sorted(Comparator.comparing((Batch b) -> MedicusFilenameParser.parseBatchIdentifier(b.getBatchIdentifier()))
                        .thenComparing(Batch::getBatchId))
                .collect(Collectors.toList());
        for (Batch batch : ordered) {
            ret.put(batch, nextSequenceNumber++);
        }
        return ret;
    }
}
