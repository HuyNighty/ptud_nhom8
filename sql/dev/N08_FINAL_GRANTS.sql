-- Additive development grants for the integrated flows. Execute as the approved local SQL administrator.
IF DATALENGTH(DB_NAME())<>30 OR DB_NAME() COLLATE Latin1_General_100_BIN2 NOT LIKE
    N'N08Dev[_][0-9a-f][0-9a-f][0-9a-f][0-9a-f][0-9a-f][0-9a-f][0-9a-f][0-9a-f]'
    THROW 52400, 'Requires isolated N08Dev database', 1;
DECLARE @login sysname = N'n08dev_' + RIGHT(DB_NAME(),8);
IF NOT EXISTS (
    SELECT 1 FROM sys.database_principals dp
    JOIN sys.server_principals sp ON sp.sid=dp.sid
    WHERE dp.name=@login AND sp.name=@login AND dp.type='S')
    OR COALESCE(IS_ROLEMEMBER('db_owner',@login),1)<>0
    OR COALESCE(IS_SRVROLEMEMBER('sysadmin',@login),1)<>0
    THROW 52401, 'Expected restricted matching SQL login and user', 1;
DECLARE @principal nvarchar(258) = QUOTENAME(@login);
SET XACT_ABORT ON;
BEGIN TRY
    BEGIN TRANSACTION;
    EXEC (N'GRANT SELECT, INSERT ON OBJECT::dbo.BanGiaoCa TO ' + @principal);
    EXEC (N'GRANT SELECT, INSERT ON OBJECT::dbo.CaLamViec TO ' + @principal);
    EXEC (N'GRANT SELECT, INSERT ON OBJECT::dbo.ChiDinhCanLamSang TO ' + @principal);
    EXEC (N'GRANT SELECT, INSERT ON OBJECT::dbo.ChiTietDanhGia TO ' + @principal);
    EXEC (N'GRANT SELECT, INSERT ON OBJECT::dbo.ChiTietDieuChinhKho TO ' + @principal);
    EXEC (N'GRANT SELECT, INSERT ON OBJECT::dbo.ChiTietDieuTri TO ' + @principal);
    EXEC (N'GRANT SELECT, INSERT ON OBJECT::dbo.ChiTietDonThuoc TO ' + @principal);
    EXEC (N'GRANT INSERT ON OBJECT::dbo.ChiTietHoaDon TO ' + @principal);
    EXEC (N'GRANT SELECT, INSERT ON OBJECT::dbo.ChiTietPhieuNhap TO ' + @principal);
    EXEC (N'GRANT SELECT, INSERT ON OBJECT::dbo.ChiTietPhieuXuat TO ' + @principal);
    EXEC (N'GRANT SELECT, INSERT ON OBJECT::dbo.ChiTietYeuCauCapPhat TO ' + @principal);
    EXEC (N'GRANT SELECT, INSERT ON OBJECT::dbo.DanhGiaNhanSu TO ' + @principal);
    EXEC (N'GRANT SELECT, INSERT ON OBJECT::dbo.DonThuoc TO ' + @principal);
    EXEC (N'GRANT INSERT ON OBJECT::dbo.HoaDon TO ' + @principal);
    EXEC (N'GRANT INSERT ON OBJECT::dbo.KeHoachDieuTri TO ' + @principal);
    EXEC (N'GRANT INSERT ON OBJECT::dbo.LichHen TO ' + @principal);
    EXEC (N'GRANT INSERT ON OBJECT::dbo.LoHang TO ' + @principal);
    EXEC (N'GRANT SELECT, INSERT ON OBJECT::dbo.PhanBoCapPhat TO ' + @principal);
    EXEC (N'GRANT SELECT, INSERT ON OBJECT::dbo.PhanCong TO ' + @principal);
    EXEC (N'GRANT SELECT, INSERT ON OBJECT::dbo.PhieuDieuChinhKho TO ' + @principal);
    EXEC (N'GRANT SELECT, INSERT ON OBJECT::dbo.PhieuNhapKho TO ' + @principal);
    EXEC (N'GRANT SELECT, INSERT ON OBJECT::dbo.PhieuXuatKho TO ' + @principal);
    EXEC (N'GRANT INSERT ON OBJECT::dbo.TaiKhoan TO ' + @principal);
    EXEC (N'GRANT INSERT ON OBJECT::dbo.ThanhToan TO ' + @principal);
    EXEC (N'GRANT SELECT, INSERT ON OBJECT::dbo.TraNhaCungCap TO ' + @principal);
    EXEC (N'GRANT SELECT, INSERT ON OBJECT::dbo.YeuCauCapPhat TO ' + @principal);
    EXEC (N'GRANT SELECT, INSERT ON OBJECT::dbo.YeuCauHuyHoaDon TO ' + @principal);
    EXEC (N'GRANT UPDATE (trangThai, maTaiKhoanXacNhan, thoiGianXacNhan, ghiChuXacNhan, coChenhLech, tienMatThucDem, maTaiKhoanHuy, thoiGianHuy, lyDoHuy) ON OBJECT::dbo.BanGiaoCa TO ' + @principal);
    EXEC (N'GRANT UPDATE (ketQua, thoiGianKetQua, trangThai) ON OBJECT::dbo.ChiDinhCanLamSang TO ' + @principal);
    EXEC (N'GRANT UPDATE (ngayDuKien, trangThai, ngayThucHien, ketQua, maNhanVienThucHien, donGiaChot) ON OBJECT::dbo.ChiTietDieuTri TO ' + @principal);
    EXEC (N'GRANT UPDATE (soLuongCapPhat, maLoCapPhat) ON OBJECT::dbo.ChiTietYeuCauCapPhat TO ' + @principal);
    EXEC (N'GRANT UPDATE (ngayDanhGia, diem, nhanXet, trangThai) ON OBJECT::dbo.DanhGiaNhanSu TO ' + @principal);
    EXEC (N'GRANT UPDATE (trangThai) ON OBJECT::dbo.HoaDon TO ' + @principal);
    EXEC (N'GRANT UPDATE (trangThai, lyDoHuy) ON OBJECT::dbo.KeHoachDieuTri TO ' + @principal);
    EXEC (N'GRANT UPDATE (trangThai, lyDoHuy) ON OBJECT::dbo.LichHen TO ' + @principal);
    EXEC (N'GRANT UPDATE (soLuongTon) ON OBJECT::dbo.LoHang TO ' + @principal);
    EXEC (N'GRANT UPDATE (hoTen, soDienThoai, ngaySinh, gioiTinh, email, chuyenMon, trangThai, ngayNghiViec) ON OBJECT::dbo.NhanVien TO ' + @principal);
    EXEC (N'GRANT UPDATE (maCa, trangThai, lyDoHuy) ON OBJECT::dbo.PhanCong TO ' + @principal);
    EXEC (N'GRANT UPDATE (trangThai, maTaiKhoanDuyet, thoiGianDuyet, ghiChuDuyet) ON OBJECT::dbo.PhieuDieuChinhKho TO ' + @principal);
    EXEC (N'GRANT UPDATE (voHieuLuc, lyDoVoHieu, trangThai, capNhatLuc, khoaLuc, khoaDen, nguonKhoa, lyDoKhoa, vaiTro) ON OBJECT::dbo.TaiKhoan TO ' + @principal);
    EXEC (N'GRANT UPDATE (trangThai, maTaiKhoanHuy, thoiGianHuy, lyDoHuy) ON OBJECT::dbo.ThanhToan TO ' + @principal);
    EXEC (N'GRANT UPDATE (trangThai, maTaiKhoanXuLy, thoiGianXuLy, ghiChuXuLy, maPhieuXuat) ON OBJECT::dbo.YeuCauCapPhat TO ' + @principal);
    EXEC (N'GRANT UPDATE (trangThai, maTaiKhoanDuyet, thoiGianDuyet, lyDoDuyet) ON OBJECT::dbo.YeuCauHuyHoaDon TO ' + @principal);
    EXEC (N'GRANT DELETE ON OBJECT::dbo.ChiTietDanhGia TO ' + @principal);
    COMMIT TRANSACTION;
END TRY
BEGIN CATCH
    IF XACT_STATE()<>0 ROLLBACK TRANSACTION;
    THROW;
END CATCH;
