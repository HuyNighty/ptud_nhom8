IF DATALENGTH(DB_NAME())<>30 OR DB_NAME() COLLATE Latin1_General_100_BIN2 NOT LIKE
    N'N08Dev[_][0-9a-f][0-9a-f][0-9a-f][0-9a-f][0-9a-f][0-9a-f][0-9a-f][0-9a-f]'
    THROW 52300, N'Chỉ chạy trên cơ sở dữ liệu dev cô lập.', 1;
SET XACT_ABORT ON;
BEGIN TRANSACTION;

ALTER TABLE dbo.KeHoachDieuTri DROP CONSTRAINT CK_KeHoach_TrangThai, CK_KeHoach_Huy;
ALTER TABLE dbo.KeHoachDieuTri WITH CHECK ADD
    CONSTRAINT CK_KeHoach_TrangThai CHECK
        (trangThai IN ('CHO_DONG_Y','DANG_THUC_HIEN','HOAN_THANH','DA_HUY','TU_CHOI')),
    CONSTRAINT CK_KeHoach_Huy CHECK (trangThai NOT IN ('DA_HUY','TU_CHOI') OR lyDoHuy IS NOT NULL);

ALTER TABLE dbo.ChiTietDieuTri DROP CONSTRAINT CK_CTDieuTri_TrangThai;
ALTER TABLE dbo.ChiTietDieuTri WITH CHECK ADD CONSTRAINT CK_CTDieuTri_TrangThai CHECK
    (trangThai IN ('CHO_DONG_Y','CHUA_THUC_HIEN','DA_THUC_HIEN','DA_HUY'));
ALTER TABLE dbo.ChiTietDieuTri ADD donGiaChot DECIMAL(18,0) NULL;
-- Compile this statement after SQL Server has added the column in the same transaction.
EXEC sys.sp_executesql N'ALTER TABLE dbo.ChiTietDieuTri WITH CHECK ADD CONSTRAINT CK_CTDieuTri_DonGiaChot
    CHECK (donGiaChot IS NULL OR (donGiaChot >= 0 AND trangThai <> ''CHO_DONG_Y''));';

COMMIT TRANSACTION;
