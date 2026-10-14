CREATE TABLE notebook_outputs (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    notebook_id UUID NOT NULL UNIQUE REFERENCES research_notebooks(id),
    summary TEXT NOT NULL,
    mindmap JSONB,
    audio_overview_url TEXT,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    deleted_at TIMESTAMPTZ,
    created_by UUID,
    updated_by UUID,
    version BIGINT NOT NULL DEFAULT 0
);

CREATE INDEX idx_notebook_outputs_notebook ON notebook_outputs(notebook_id) WHERE deleted_at IS NULL;
