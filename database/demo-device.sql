-- Local MySQL demo only. Register a fictional ELDER named demo_elder and open their health profile first.
-- Never substitute a real user or device. No existing device bindings are overwritten.
-- Select the isolated demo schema first.
INSERT INTO health_device (device_id, elderly_id, token_hash, status)
SELECT 'demo-band-01', a.id, SHA2('demo-only-band-token', 256), 'ENABLED'
FROM user_account a JOIN health_profile p ON p.elderly_id = a.id
WHERE a.username = 'demo_elder' AND a.role = 'ELDER' AND a.status = 'ENABLED'
AND NOT EXISTS (SELECT 1 FROM health_device WHERE device_id = 'demo-band-01');

SELECT d.device_id, d.elderly_id, d.status FROM health_device d
JOIN user_account a ON a.id = d.elderly_id
WHERE a.username = 'demo_elder' AND d.device_id = 'demo-band-01';
