-- Candidate for a dedicated local development database. Run manually after V6.
IF @@TRANCOUNT<>0
BEGIN
    RAISERROR(N'Cần chạy V10 trên transaction riêng.',16,1);
    RETURN;
END;
IF DATALENGTH(DB_NAME())<>30 OR DB_NAME() COLLATE Latin1_General_100_BIN2 NOT LIKE
    N'N08Dev[_][0-9a-f][0-9a-f][0-9a-f][0-9a-f][0-9a-f][0-9a-f][0-9a-f][0-9a-f]'
    THROW 52100,N'Chỉ chạy trên cơ sở dữ liệu dev cô lập.',1;
SET XACT_ABORT ON;
BEGIN TRY
    BEGIN TRANSACTION;
    DECLARE @lockResult int;
    EXEC @lockResult=sys.sp_getapplock @Resource=N'N08_INVENTORY_SCHEMA_V10',
        @LockMode='Exclusive',@LockOwner='Transaction',@LockTimeout=5000;
    IF @lockResult<0 THROW 52103,N'Đang có lượt chạy migration kho khác.',1;
    IF OBJECT_ID(N'dbo.YeuCauCapPhat',N'U') IS NULL OR OBJECT_ID(N'dbo.ChiTietPhieuXuat',N'U') IS NULL
        OR NOT EXISTS(SELECT 1 FROM sys.check_constraints WHERE name=N'CK_YCCP_TrangThai' AND parent_object_id=OBJECT_ID(N'dbo.YeuCauCapPhat'))
        OR NOT EXISTS(SELECT 1 FROM sys.check_constraints WHERE name=N'CK_YCCP_CapPhat' AND parent_object_id=OBJECT_ID(N'dbo.YeuCauCapPhat'))
        THROW 52104,N'Thiếu bảng hoặc ràng buộc cần thiết của V5–V6.',1;
    IF OBJECT_ID(N'dbo.ChiTietYeuCauCapPhat',N'U') IS NULL OR OBJECT_ID(N'dbo.PhanBoCapPhat',N'U') IS NOT NULL
        THROW 52102,N'Cần V6 và chưa có V10.',1;
    CREATE TABLE dbo.PhanBoCapPhat (
        maYeuCau varchar(10) NOT NULL,
        soThuTu smallint NOT NULL,
        maPhieuXuat varchar(10) NOT NULL,
        maLo varchar(10) NOT NULL,
        soLuong int NOT NULL CHECK(soLuong>0),
        CONSTRAINT PK_PhanBoCapPhat PRIMARY KEY(maYeuCau,soThuTu,maPhieuXuat,maLo),
        CONSTRAINT FK_PBCP_YeuCau FOREIGN KEY(maYeuCau,soThuTu) REFERENCES dbo.ChiTietYeuCauCapPhat(maYeuCau,soThuTu),
        CONSTRAINT FK_PBCP_PhieuXuat FOREIGN KEY(maPhieuXuat,maLo) REFERENCES dbo.ChiTietPhieuXuat(maPhieuXuat,maLo)
    );
    INSERT dbo.PhanBoCapPhat(maYeuCau,soThuTu,maPhieuXuat,maLo,soLuong)
    SELECT d.maYeuCau,d.soThuTu,y.maPhieuXuat,d.maLoCapPhat,d.soLuongCapPhat
    FROM dbo.ChiTietYeuCauCapPhat d JOIN dbo.YeuCauCapPhat y ON y.maYeuCau=d.maYeuCau
    WHERE d.soLuongCapPhat>0;
    ALTER TABLE dbo.YeuCauCapPhat DROP CONSTRAINT CK_YCCP_TrangThai, CK_YCCP_CapPhat;
    ALTER TABLE dbo.YeuCauCapPhat WITH CHECK ADD
        CONSTRAINT CK_YCCP_TrangThai CHECK(trangThai IN ('CHO_DUYET','DA_DUYET','TU_CHOI','DA_CAP_PHAT','CAP_MOT_PHAN')),
        CONSTRAINT CK_YCCP_CapPhat CHECK(trangThai NOT IN ('DA_CAP_PHAT','CAP_MOT_PHAN') OR maPhieuXuat IS NOT NULL);
    COMMIT TRANSACTION;
END TRY
BEGIN CATCH
    IF XACT_STATE()<>0 ROLLBACK TRANSACTION;
    THROW;
END CATCH;
