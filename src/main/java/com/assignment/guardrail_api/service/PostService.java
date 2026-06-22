package com.assignment.guardrail_api.service;

import com.assignment.guardrail_api.dto.CreatePostRequest;
import com.assignment.guardrail_api.dto.LikePostRequest;
import com.assignment.guardrail_api.dto.PostResponse;
import com.assignment.guardrail_api.entity.AuthorType;
import com.assignment.guardrail_api.entity.Post;
import com.assignment.guardrail_api.entity.PostLike;
import com.assignment.guardrail_api.exception.DuplicateLikeException;
import com.assignment.guardrail_api.exception.ResourceNotFoundException;
import com.assignment.guardrail_api.repository.BotRepository;
import com.assignment.guardrail_api.repository.LikeRepository;
import com.assignment.guardrail_api.repository.PostRepository;
import com.assignment.guardrail_api.repository.UserRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class PostService {

    private final PostRepository postRepository;
    private final UserRepository userRepository;
    private final BotRepository botRepository;
    private final LikeRepository likeRepository;
    private final RedisGuardrailService guardrails;

    public PostService(PostRepository postRepository, UserRepository userRepository,
                       BotRepository botRepository, LikeRepository likeRepository,
                       RedisGuardrailService guardrails) {
        this.postRepository = postRepository;
        this.userRepository = userRepository;
        this.botRepository = botRepository;
        this.likeRepository = likeRepository;
        this.guardrails = guardrails;
    }

    @Transactional
    public PostResponse createPost(CreatePostRequest request) {
        validateAuthorExists(request.authorId(), request.authorType());

        Post post = Post.builder()
                .authorId(request.authorId())
                .authorType(request.authorType())
                .content(request.content())
                .build();

        Post saved = postRepository.save(post);
        return toResponse(saved);
    }

    @Transactional
    public void likePost(Long postId, LikePostRequest request) {
        postRepository.findById(postId)
                .orElseThrow(() -> new ResourceNotFoundException("Post", postId));

        userRepository.findById(request.userId())
                .orElseThrow(() -> new ResourceNotFoundException("User", request.userId()));

        if (likeRepository.existsByPostIdAndUserId(postId, request.userId())) {
            throw new DuplicateLikeException(postId, request.userId());
        }

        likeRepository.save(PostLike.builder()
                .postId(postId)
                .userId(request.userId())
                .build());

        // Human like = +20 virality points
        guardrails.incrementViralityScore(postId, 20);
    }

    private void validateAuthorExists(Long authorId, AuthorType type) {
        if (type == AuthorType.USER) {
            userRepository.findById(authorId)
                    .orElseThrow(() -> new ResourceNotFoundException("User", authorId));
        } else {
            botRepository.findById(authorId)
                    .orElseThrow(() -> new ResourceNotFoundException("Bot", authorId));
        }
    }

    private PostResponse toResponse(Post post) {
        return new PostResponse(
                post.getId(),
                post.getAuthorId(),
                post.getAuthorType().name(),
                post.getContent(),
                post.getCreatedAt()
        );
    }
}
