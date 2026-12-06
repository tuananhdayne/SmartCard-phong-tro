-- Rút gọn dữ liệu: giữ 5 phòng thật (id 1..5), chủ trọ + tài khoản thật; xóa toàn bộ dữ liệu [DEMO].
-- Sao lưu trước khi chạy: pg_dump -Fc qlpt_db > _saoluu_db_qlpt_truoc_khi_xoa.dump
BEGIN;

CREATE TEMP TABLE keep_rooms AS SELECT id FROM rooms WHERE id IN (1, 2, 3, 4, 5);
CREATE TEMP TABLE del_rooms  AS SELECT id FROM rooms WHERE id NOT IN (SELECT id FROM keep_rooms);
CREATE TEMP TABLE del_props  AS SELECT id FROM properties p
    WHERE NOT EXISTS (SELECT 1 FROM rooms r JOIN keep_rooms k ON k.id = r.id WHERE r.property_id = p.id);
CREATE TEMP TABLE del_users  AS SELECT id FROM users WHERE email LIKE '%@demo.qlpt';
CREATE TEMP TABLE del_contracts AS SELECT id FROM contracts
    WHERE room_id IN (SELECT id FROM del_rooms) OR tenant_id IN (SELECT id FROM del_users);
CREATE TEMP TABLE del_invoices AS SELECT id FROM invoices WHERE contract_id IN (SELECT id FROM del_contracts);
CREATE TEMP TABLE del_cards AS SELECT id FROM smart_cards
    WHERE room_id IN (SELECT id FROM del_rooms) OR tenant_id IN (SELECT id FROM del_users)
       OR contract_id IN (SELECT id FROM del_contracts);

-- Thẻ
DELETE FROM card_transactions WHERE card_id IN (SELECT id FROM del_cards);
DELETE FROM card_access_logs  WHERE card_id IN (SELECT id FROM del_cards);
DELETE FROM smart_card_keys   WHERE card_uid IN (SELECT card_uid FROM smart_cards WHERE id IN (SELECT id FROM del_cards));
DELETE FROM smart_cards       WHERE id IN (SELECT id FROM del_cards);
-- Hóa đơn / hợp đồng
DELETE FROM payments          WHERE invoice_id IN (SELECT id FROM del_invoices);
DELETE FROM invoice_details   WHERE invoice_id IN (SELECT id FROM del_invoices);
DELETE FROM invoices          WHERE id IN (SELECT id FROM del_invoices);
DELETE FROM contract_histories WHERE contract_id IN (SELECT id FROM del_contracts) OR changed_by_user_id IN (SELECT id FROM del_users);
DELETE FROM roommates         WHERE contract_id IN (SELECT id FROM del_contracts);
DELETE FROM contracts         WHERE id IN (SELECT id FROM del_contracts);
-- Phòng
DELETE FROM incidents         WHERE room_id IN (SELECT id FROM del_rooms) OR tenant_id IN (SELECT id FROM del_users);
DELETE FROM room_services     WHERE room_id IN (SELECT id FROM del_rooms);
DELETE FROM room_status_histories WHERE room_id IN (SELECT id FROM del_rooms) OR changed_by_user_id IN (SELECT id FROM del_users);
DELETE FROM tenant_histories  WHERE room_id IN (SELECT id FROM del_rooms) OR tenant_id IN (SELECT id FROM del_users);
DELETE FROM utility_readings  WHERE room_id IN (SELECT id FROM del_rooms);
DELETE FROM rooms             WHERE id IN (SELECT id FROM del_rooms);
DELETE FROM properties        WHERE id IN (SELECT id FROM del_props);
-- Người dùng demo
DELETE FROM landlord_bank_accounts WHERE user_id IN (SELECT id FROM del_users);
DELETE FROM notifications     WHERE user_id IN (SELECT id FROM del_users);
DELETE FROM system_audit_logs WHERE user_id IN (SELECT id FROM del_users);
DELETE FROM tenant_profiles   WHERE user_id IN (SELECT id FROM del_users);
DELETE FROM users             WHERE id IN (SELECT id FROM del_users);

COMMIT;
