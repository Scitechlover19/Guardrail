package com.assignment.guardrail_api.service;

import com.assignment.guardrail_api.dto.CommentResponse;
import com.assignment.guardrail_api.dto.CreateCommentRequest;
import com.assignment.guardrail_api.entity.AuthorType;
import com.assignment.guardrail_api.entity.Bot;
import com.assignment.guardrail_api.entity.Comment;
import com.assignment.guardrail_api.entity.Post;
import com.assignment.guardrail_api.exception.GuardrailRejectedException;
import com.assignment.guardrail_api.exception.ResourceNotFoundException;
import com.assignment.guardrail_api.repository.BotRepository;
import com.assignment.guardrail_api.repository.CommentRepository;
import com.assignment.guardrail_api.repository.PostRepository;
import com.assignment.guardrail_api.repository.UserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class CommentService {

    private static final Logger log = LoggerFactory.getLogger(CommentService.class);

    private final CommentRepository commentRepository;
    private final PostRepository postRepository;
    private final UserRepository userRepository;
    private final BotRepository botRepository;
    private final RedisGuardrailService guardrails;
    private final NotificationService notifications;

    public CommentService(CommentRepository commentRepository, PostRepository postRepository,
                          UserRepository userRepository, BotRepository botRepository,
                          RedisGuardrailService guardrails, NotificationService notifications) {
        this.commentRepository = commentRepository;
        this.postRepository = postRepository;
        this.userRepository = userRepository;
        this.botRepository = botRepository;
        this.guardrails = guardrails;
        this.notifications = notifications;
    }

    @Transactional
    public CommentResponse addComment(Long postId, CreateCommentRequest request) {
        Post post = postRepository.findById(postId)
                .orElseThrow(() -> new ResourceNotFoundException("Post", postId));

        // Determine depth from parent (if threading), otherwise it's a top-level comment
        int depth = 1;
        if (request.parentCommentId() != null) {
            Comment parent = commentRepository.findById(request.parentCommentId())
                    .orElseThrow(() -> new ResourceNotFoundException("Comment", request.parentCommentId()));
            depth = parent.getDepthLevel() + 1;
        }

        // Vertical cap no thread goes deeper than 20
        if (depth > 20) {
            throw new GuardrailRejectedException("Thread depth exceeds maximum of 20 levels");
        }

        // Run the right set of guardrails based on who's commenting
        if (request.authorType() == AuthorType.BOT) {
            enforceBotGuardrails(postId, request.authorId(), post);
        } else {
            userRepository.findById(request.authorId())
                    .orElseThrow(() -> new ResourceNotFoundException("User", request.authorId()));
        }

        // All checks passed — persist the comment
        Comment comment = Comment.builder()
                .postId(postId)
                .authorId(request.authorId())
                .authorType(request.authorType())
                .content(request.content())
                .depthLevel(depth)
                .build();

        Comment saved;
        try {
            saved = commentRepository.saveAndFlush(comment);
        } catch (Exception e) {
            // DB write failed after Redis already let this bot through — undo the counter
            if (request.authorType() == AuthorType.BOT) {
                guardrails.rollbackBotCount(postId);
            }
            throw e;
        }

        // Virality boost: bot reply = +1, human comment = +50
        int points = (request.authorType() == AuthorType.BOT) ? 1 : 50;
        guardrails.incrementViralityScore(postId, points);

        // Queue/send notification if a bot just replied to a human's post
        if (request.authorType() == AuthorType.BOT && post.getAuthorType() == AuthorType.USER) {
            String botName = botRepository.findById(request.authorId())
                    .map(Bot::getName).orElse("Unknown Bot");
            notifications.handleBotInteraction(post.getAuthorId(), botName, postId);
        }

        return toResponse(saved);
    }

    /**
     * Single atomic Redis call that checks horizontal cap + cooldown
     * and commits both counters only if everything passes.
     */
    private void enforceBotGuardrails(Long postId, Long botId, Post post) {
        botRepository.findById(botId)
                .orElseThrow(() -> new ResourceNotFoundException("Bot", botId));

        Long humanAuthorId = (post.getAuthorType() == AuthorType.USER)
                ? post.getAuthorId()
                : null;

        long result = guardrails.attemptBotComment(postId, botId, humanAuthorId);

        if (result == -1) {
            throw new GuardrailRejectedException(
                    "Post " + postId + " has reached the maximum of 100 bot replies");
        }
        if (result == -2) {
            throw new GuardrailRejectedException(
                    "Bot " + botId + " is on cooldown with this user. Try again in 10 minutes.");
        }
    }

    private CommentResponse toResponse(Comment c) {
        return new CommentResponse(
                c.getId(), c.getPostId(), c.getAuthorId(),
                c.getAuthorType().name(), c.getContent(),
                c.getDepthLevel(), c.getCreatedAt()
        );
    }
}
