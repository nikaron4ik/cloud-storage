CREATE TABLE nodes (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    owner_id uuid NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    parent_id uuid REFERENCES nodes(id) ON DELETE CASCADE,
    name varchar(255) NOT NULL,
    type varchar(16) NOT NULL,
    size_bytes bigint NOT NULL DEFAULT 0,
    mime_type varchar(255),
    created_at timestamp with time zone NOT NULL DEFAULT now(),
    updated_at timestamp with time zone NOT NULL DEFAULT now(),

    CONSTRAINT check_node_type CHECK (type IN ('FOLDER', 'FILE')),
    CONSTRAINT unique_nodes_owner_parent_name UNIQUE NULLS NOT DISTINCT (owner_id, parent_id, name)
);

CREATE INDEX idx_nodes_parent_id ON nodes(parent_id);

CREATE INDEX idx_nodes_owner_id ON nodes(owner_id);