IF DATALENGTH(DB_NAME())<>30 OR DB_NAME() COLLATE Latin1_General_100_BIN2 NOT LIKE
    N'N08Dev[_][0-9a-f][0-9a-f][0-9a-f][0-9a-f][0-9a-f][0-9a-f][0-9a-f][0-9a-f]'
    THROW 52300, N'Chỉ chạy trên cơ sở dữ liệu dev cô lập.', 1;
SET XACT_ABORT ON;
BEGIN TRANSACTION;

ALTER TABLE dbo.LichHen ADD thoiLuongPhut SMALLINT NOT NULL
    CONSTRAINT DF_LichHen_ThoiLuongPhut DEFAULT (30) WITH VALUES;
EXEC sys.sp_executesql N'ALTER TABLE dbo.LichHen WITH CHECK ADD CONSTRAINT CK_LichHen_ThoiLuongPhut
    CHECK (thoiLuongPhut IN (30, 60, 90));';

COMMIT TRANSACTION;
