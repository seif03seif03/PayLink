UPDATE notification_template
SET body_template = 'Payment {{reference}} to {{biller}} completed. Bill EGP {{amount}}. Total EGP {{total}}.'
WHERE template_code IN ('PAYMENT_COMPLETED_SMS', 'PAYMENT_COMPLETED_PUSH')
AND body_template = 'Payment {{reference}} completed. Total EGP {{total}}.';
