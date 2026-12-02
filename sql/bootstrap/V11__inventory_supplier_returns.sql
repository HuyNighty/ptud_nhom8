-- Local candidate. Apply manually to an approved isolated dev database.
IF @@TRANCOUNT<>0
BEGIN
    RAISERROR(N'Cần chạy V11 trên transaction riêng.',16,1);
    RETURN;
END;
IF DATALENGTH(DB_NAME())<>30 OR DB_NAME() COLLATE Latin1_General_100_BIN2 NOT LIKE
    N'N08Dev[_][0-9a-f][0-9a-f][0-9a-f][0-9a-f][0-9a-f][0-9a-f][0-9a-f][0-9a-f]'
    THROW 52110,N'Chỉ chạy trên cơ sở dữ liệu dev cô lập.',1;
SET XACT_ABORT ON;
BEGIN TRY
    BEGIN TRANSACTION;
    DECLARE @lockResult int;
    EXEC @lockResult=sys.sp_getapplock @Resource=N'N08_INVENTORY_SCHEMA_V11',
        @LockMode='Exclusive',@LockOwner='Transaction',@LockTimeout=5000;
    IF @lockResult<0 THROW 52113,N'Đang có lượt chạy migration kho khác.',1;
    IF OBJECT_ID(N'dbo.ChiTietPhieuNhap',N'U') IS NULL OR OBJECT_ID(N'dbo.ChiTietPhieuXuat',N'U') IS NULL
        OR OBJECT_ID(N'dbo.TraNhaCungCap',N'U') IS NOT NULL
        THROW 52112,N'Cần chứng từ kho V5 và chưa có V11.',1;
    CREATE TABLE dbo.TraNhaCungCap (
        maPhieuXuat varchar(10) NOT NULL CONSTRAINT PK_TraNhaCungCap PRIMARY KEY,
        maPhieuNhapGoc varchar(10) NOT NULL,
        maLo varchar(10) NOT NULL,
        CONSTRAINT FK_TNCC_Xuat FOREIGN KEY(maPhieuXuat,maLo) REFERENCES dbo.ChiTietPhieuXuat(maPhieuXuat,maLo),
        CONSTRAINT FK_TNCC_Nhap FOREIGN KEY(maPhieuNhapGoc,maLo) REFERENCES dbo.ChiTietPhieuNhap(maPhieuNhap,maLo)
    );
    COMMIT TRANSACTION;
END TRY
BEGIN CATCH
    IF XACT_STATE()<>0 ROLLBACK TRANSACTION;
    THROW;
END CATCH;
