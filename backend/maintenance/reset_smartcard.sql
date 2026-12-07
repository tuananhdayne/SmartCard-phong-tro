-- XÓA SẠCH DỮ LIỆU THẺ (dùng khi đổi giao thức bảo mật thẻ / làm lại demo).
-- Hibernate (ddl-auto=update) sẽ tự tạo lại bảng với cấu trúc mới khi chạy backend.
-- Chạy: psql -h localhost -U postgres -d qlpt_db -f maintenance/reset_smartcard.sql
-- Sau đó xóa ảnh thẻ: thư mục BackEnd/storage/cards
BEGIN;
DROP TABLE IF EXISTS card_transactions CASCADE;
DROP TABLE IF EXISTS card_access_logs CASCADE;
DROP TABLE IF EXISTS smart_card_keys CASCADE;
DROP TABLE IF EXISTS smart_cards CASCADE;
COMMIT;
