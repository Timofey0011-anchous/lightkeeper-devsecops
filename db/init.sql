CREATE TABLE equipment (
    id uuid PRIMARY KEY,
    kind text NOT NULL CHECK (kind IN ('flashlight', 'battery')),
    name varchar(100) NOT NULL,
    model varchar(100) NOT NULL,
    power_type varchar(50) NOT NULL,
    capacity_mah integer,
    status text NOT NULL CHECK (status IN ('ready', 'needs_service', 'retired')),
    CHECK ((kind = 'battery' AND capacity_mah IS NOT NULL AND capacity_mah > 0)
        OR (kind = 'flashlight' AND capacity_mah IS NULL))
);

CREATE TABLE maintenance (
    id uuid PRIMARY KEY,
    equipment_id uuid NOT NULL REFERENCES equipment(id) ON DELETE CASCADE,
    performed_on date NOT NULL,
    operation varchar(100) NOT NULL,
    note varchar(1000) NOT NULL DEFAULT ''
);

CREATE INDEX maintenance_equipment_date ON maintenance(equipment_id, performed_on, id);
