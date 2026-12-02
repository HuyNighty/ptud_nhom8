-- Migration candidate for coordinator review. Apply only to an authorized N08Dev database.
SET XACT_ABORT ON;
IF DB_NAME() COLLATE Latin1_General_100_BIN2 NOT LIKE 'N08Dev[_]%'
   OR LEN(DB_NAME()) <> 15
   OR RIGHT(DB_NAME(),8) COLLATE Latin1_General_100_BIN2 LIKE '%[^0-9a-f]%'
    THROW 51301, 'Requires isolated N08Dev database', 1;

BEGIN TRANSACTION;
IF COL_LENGTH('dbo.BanGiaoCa','tienMatDuKien') IS NULL
    ALTER TABLE dbo.BanGiaoCa ADD tienMatDuKien decimal(38,0) NULL;
IF COL_LENGTH('dbo.BanGiaoCa','tienMatThucDem') IS NULL
    ALTER TABLE dbo.BanGiaoCa ADD tienMatThucDem decimal(18,0) NULL;

IF OBJECT_ID('dbo.CK_BanGiaoCa_TienMat','C') IS NULL
    EXEC(N'ALTER TABLE dbo.BanGiaoCa WITH CHECK ADD CONSTRAINT CK_BanGiaoCa_TienMat CHECK (
        (tienMatDuKien IS NULL AND tienMatThucDem IS NULL)
        OR (tienMatDuKien IS NOT NULL AND (
            (trangThai IN (''CHO_BAN_GIAO'',''DA_HUY'') AND tienMatThucDem IS NULL)
            OR (trangThai=''DA_BAN_GIAO'' AND tienMatThucDem IS NOT NULL AND tienMatThucDem>=0
                AND (tienMatThucDem=tienMatDuKien OR (coChenhLech=1
                     AND NULLIF(LTRIM(RTRIM(ghiChuXacNhan)),N'''') IS NOT NULL)))
        ))
    )');
COMMIT;
