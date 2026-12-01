SELECT count(*) AS customers FROM customers;
SELECT count(*) AS bouquets FROM bouquets;
SELECT count(*) AS orders FROM orders;
SELECT o.order_number, c.full_name, b.name, o.total_price, o.status, o.order_date, o.delivery_date, o.paid, o.archived
FROM orders o JOIN customers c ON c.id=o.customer_id JOIN bouquets b ON b.id=o.bouquet_id ORDER BY o.order_number;
SELECT last_value, is_called FROM order_number_seq;
SELECT CASE WHEN total_price < 3000 THEN 'LOW' WHEN total_price < 5000 THEN 'MEDIUM' ELSE 'HIGH' END AS category, count(*)
FROM orders GROUP BY 1 ORDER BY 1;
