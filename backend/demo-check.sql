SELECT CASE WHEN total_price < 3000 THEN 'LOW' WHEN total_price < 5000 THEN 'MEDIUM' ELSE 'HIGH' END AS category, count(*)
FROM orders GROUP BY 1 ORDER BY 1;
