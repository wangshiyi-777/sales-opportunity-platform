-- 【手工执行 / 非自动】20261211 文件 URL 域名从明文 13712 切到 HTTPS 正式站。
--
-- 为什么单独放 manual/ 且不以 channel-business-upgrade- 开头：
--   deploy-live.sh 会自动按文件名前缀执行 channel-business-upgrade-*.sql。
--   本脚本若被自动执行，会把这些绝对 URL 改到 https://sj.letoak.top:8443/upload/...，
--   但线上 sj-letoak.conf 在「安全头 + location /upload/」下发之前并不可用该路径，
--   附件会被 try_files 回落到 index.html（下载得到首页 HTML）。因此必须**手工、在 nginx 下发并验证后**再执行。
--
-- 前置条件（缺一不可）：
--   1) 已把仓库 deploy/tencent/nginx-site-sj.letoak.top.conf 下发到服务器
--      /opt/1panel/www/conf.d/sj-letoak.conf，并 nginx -t && nginx -s reload。
--   2) 已确认该 conf 含 `location /upload/ { alias /www/channel-sales-upload/; ... }`。
--   3) 已用 curl 验证「某个已知附件」经 https://sj.letoak.top:8443/upload/... 返回 200 且不是 HTML，
--      例如：
--        curl -sI https://sj.letoak.top:8443/upload/20261130/meeting.txt | head
--        （应 200；若返回 200 且 content-type 为 text/html / 内容是首页，说明 /upload/ 未生效，禁止执行本脚本）
--
-- 执行：
--   sudo docker exec -i channel-sales-mysql sh -c 'MYSQL_PWD="$MYSQL_ROOT_PASSWORD" mysql -uroot --default-character-set=utf8mb4 sales_platform' \
--     < backend/sql/mysql/manual/20261211-file-url-https.sql
--
-- 幂等：可重复执行。
SET NAMES utf8mb4;

-- 1) 本地存储文件配置域名前缀：http://110.40.203.68:13712 -> https://sj.letoak.top:8443
UPDATE infra_file_config
SET config = REPLACE(config, 'http://110.40.203.68:13712', 'https://sj.letoak.top:8443'),
    update_time = NOW()
WHERE deleted = b'0' AND config LIKE '%http://110.40.203.68:13712%';

-- 2) 已上传文件记录 infra_file.url 的绝对地址前缀同步改 HTTPS（幂等）。
--    线上只读核查：全库仅 infra_file / infra_file_config 含该明目前缀；
--    channel_* / ai_* / ACT_* 等业务表均无命中。
UPDATE infra_file
SET url = REPLACE(url, 'http://110.40.203.68:13712', 'https://sj.letoak.top:8443'),
    update_time = NOW()
WHERE url LIKE '%http://110.40.203.68:13712%';
