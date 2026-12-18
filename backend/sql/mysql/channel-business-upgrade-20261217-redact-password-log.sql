-- 操作日志里「重置用户密码」旧记录明文带了 bcrypt 哈希，抹掉（可重复执行）。
-- 代码侧已改为不再记录密码（LogRecordConstants.SYSTEM_USER_UPDATE_PASSWORD_SUCCESS）。
SET NAMES utf8mb4;
UPDATE system_operate_log
SET action = '重置了用户密码（旧记录已脱敏）'
WHERE action REGEXP '\\$2[aby]\\$[0-9]{2}\\$';
