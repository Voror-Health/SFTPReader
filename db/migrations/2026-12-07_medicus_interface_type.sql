-- VHP SFTP Reader: interface type for Medicus IM1 bulk data extracts (software_content_type MEDICUSCSV).
--
-- Run against the SFTP Reader database:
--   mysql -h <host> -u <user> -p sftpreader < 2026-12-07_medicus_interface_type.sql
--
-- Medicus sends one ZIP per practice per run: {full|delta}-{odsCode}-{definition name}-{yyyy-mm-dd}.zip,
-- with .gpg appended when GPG encrypted and .b64 when sent unencrypted over MESH (MESH delivery is out of scope for
-- now and will be added later: set feeds up for SFTP delivery). The only raw file type is
-- "Extract" (MedicusConstants.FILE_TYPE_EXTRACT). The CSVs inside are typed by table after unzipping and don't
-- need interface_file_type rows.
--
-- Safe to re-run: it adds the interface type only if there isn't one with this name. The DDS UI's SFTP Reader page
-- can do the same (Interface Types: add MEDICUS-IM1-BULK-EXTRACT with file type Extract).

INSERT INTO interface_type (interface_type_id, interface_type_name, data_frequency_days)
SELECT COALESCE(MAX(interface_type_id), 0) + 1, 'MEDICUS-IM1-BULK-EXTRACT', 1
FROM interface_type
WHERE NOT EXISTS (SELECT 1 FROM interface_type WHERE interface_type_name = 'MEDICUS-IM1-BULK-EXTRACT');

INSERT INTO interface_file_type (interface_type_id, file_type_identifier)
SELECT interface_type_id, 'Extract'
FROM interface_type
WHERE interface_type_name = 'MEDICUS-IM1-BULK-EXTRACT'
  AND NOT EXISTS (SELECT 1 FROM interface_file_type f JOIN interface_type t ON t.interface_type_id = f.interface_type_id
                  WHERE t.interface_type_name = 'MEDICUS-IM1-BULK-EXTRACT' AND f.file_type_identifier = 'Extract');

-- A feed then needs a configuration with software_content_type 'MEDICUSCSV' (add it with the DDS UI's SFTP Reader
-- page, or by hand), e.g.:
--   INSERT INTO configuration (configuration_id, interface_type_id, poll_frequency_seconds, local_root_path,
--                              configuration_friendly_name, software_content_type, software_version)
--   SELECT 'medicus', interface_type_id, 3600, 'MEDICUS', 'Medicus extracts', 'MEDICUSCSV', '1'
--   FROM interface_type WHERE interface_type_name = 'MEDICUS-IM1-BULK-EXTRACT';
-- plus its configuration_sftp row, instance_configuration row and, if Medicus encrypts with GPG, a configuration_pgp
-- row holding our private key (sender_public_key can be empty: Medicus files are not expected to be signed).
-- software_version is not used by the Medicus implementation or transform.
--
-- Check:
--   SELECT t.*, f.file_type_identifier FROM interface_type t LEFT JOIN interface_file_type f USING (interface_type_id)
--   WHERE t.interface_type_name = 'MEDICUS-IM1-BULK-EXTRACT';
