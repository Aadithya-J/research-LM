package com.researchlm.research.application.mapper;

import com.researchlm.research.application.dto.ChatDtos;
import com.researchlm.research.application.dto.NotebookDtos;
import com.researchlm.research.application.dto.ProjectDtos;
import com.researchlm.research.application.dto.WorkflowDtos;
import com.researchlm.research.infrastructure.persistence.entity.FaqEntity;
import com.researchlm.research.infrastructure.persistence.entity.MessageEntity;
import com.researchlm.research.infrastructure.persistence.entity.NotebookOutputEntity;
import com.researchlm.research.infrastructure.persistence.entity.ProjectEntity;
import com.researchlm.research.infrastructure.persistence.entity.ResearchNotebookEntity;
import com.researchlm.research.infrastructure.persistence.entity.ResearchSourceEntity;
import com.researchlm.research.infrastructure.persistence.entity.WorkflowExecutionEntity;
import com.fasterxml.jackson.databind.JsonNode;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.UUID;

@Component
public class ResearchMapper {

    public ProjectDtos.ProjectView toProjectView(ProjectEntity entity) {
        return new ProjectDtos.ProjectView(
                entity.getId(),
                entity.getOwnerId(),
                entity.getName(),
                entity.getDescription(),
                entity.getVisibility(),
                entity.getCreatedAt(),
                entity.getUpdatedAt()
        );
    }

    public NotebookDtos.SourceView toSourceView(ResearchSourceEntity entity) {
        return new NotebookDtos.SourceView(
                entity.getId(),
                entity.getSourceType(),
                entity.getSourceUrl(),
                entity.getSourceLabel(),
                entity.getSourceContent(),
                entity.getMetadata(),
                entity.getCreatedAt()
        );
    }

    public NotebookDtos.NotebookView toNotebookView(ResearchNotebookEntity notebook, List<ResearchSourceEntity> sources) {
        return toNotebookView(notebook, sources, null);
    }

    public NotebookDtos.NotebookView toNotebookView(ResearchNotebookEntity notebook,
                                                     List<ResearchSourceEntity> sources,
                                                     NotebookDtos.OutputView output) {
        return new NotebookDtos.NotebookView(
                notebook.getId(),
                notebook.getProjectId(),
                notebook.getOwnerId(),
                notebook.getTitle(),
                notebook.getTopic(),
                notebook.getStatus(),
                notebook.getStatusMessage(),
                notebook.getCreatedAt(),
                notebook.getUpdatedAt(),
                sources.stream().map(this::toSourceView).toList(),
                output
        );
    }

    public NotebookDtos.FaqView toFaqView(com.researchlm.research.infrastructure.persistence.entity.FaqEntity entity) {
        return new NotebookDtos.FaqView(
                entity.getQuestion(),
                entity.getAnswer()
        );
    }

    public NotebookDtos.OutputView toOutputView(NotebookOutputEntity output,
                                                List<com.researchlm.research.infrastructure.persistence.entity.FaqEntity> faqs) {
        if (output == null && (faqs == null || faqs.isEmpty())) {
            return null;
        }

        String summary = output != null ? output.getSummary() : null;
        JsonNode mindmap = output != null ? output.getMindmap() : null;
        String audioOverviewUrl = output != null ? output.getAudioOverviewUrl() : null;
        List<NotebookDtos.FaqView> faqViews = faqs == null ? List.of() : faqs.stream()
                .map(this::toFaqView)
                .toList();

        return new NotebookDtos.OutputView(summary, mindmap, audioOverviewUrl, faqViews);
    }

    public ChatDtos.MessageView toMessageView(MessageEntity message) {
        return new ChatDtos.MessageView(
                message.getId(),
                message.getChatId(),
                message.getRole(),
                message.getContent(),
                message.getSequenceNo(),
                message.getMetadata(),
                message.getCreatedAt()
        );
    }

    public WorkflowDtos.WorkflowView toWorkflowView(WorkflowExecutionEntity workflow) {
        return new WorkflowDtos.WorkflowView(
                workflow.getId(),
                workflow.getNotebookId(),
                workflow.getWorkflowType(),
                workflow.getStatus(),
                workflow.getStartedAt(),
                workflow.getCompletedAt(),
                workflow.getErrorMessage(),
                workflow.getMetadata(),
                workflow.getCreatedAt()
        );
    }
}
