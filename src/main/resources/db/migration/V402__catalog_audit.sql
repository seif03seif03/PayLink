CREATE TABLE catalog_audit_record (
	id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
	operation_id UUID NOT NULL,
	actor VARCHAR(255) NOT NULL,
	action VARCHAR(100) NOT NULL,
	resource_type VARCHAR(100) NOT NULL,
	resource_id VARCHAR(100) NOT NULL,
	occurred_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
	CONSTRAINT uk_catalog_audit_operation UNIQUE (operation_id)
);

CREATE INDEX idx_catalog_audit_resource
	ON catalog_audit_record (resource_type, resource_id, occurred_at);
