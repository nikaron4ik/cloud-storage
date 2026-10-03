package gsu.cloudstorage.server.user;

import gsu.cloudstorage.api.ApiPaths;
import gsu.cloudstorage.api.dto.ErrorCode;
import gsu.cloudstorage.api.dto.UserDto;
import gsu.cloudstorage.server.auth.CurrentUser;
import gsu.cloudstorage.server.common.UnauthorizedException;
import io.swagger.v3.oas.annotations.Parameter;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
@RequestMapping(ApiPaths.V1 + "/me")
public class MeController {

    private final UserRepository userRepository;

    public MeController(UserRepository userRepository) {
        this.userRepository = userRepository;
    }

    @GetMapping
    public UserDto getMe(@Parameter(hidden = true) @CurrentUser UUID userId) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new UnauthorizedException(ErrorCode.AUTH_TOKEN_INVALID));

        return new UserDto(
                user.getId(),
                user.getEmail(),
                user.getDisplayName(),
                user.getQuotaBytes(),
                user.getUsedBytes()
        );
    }
}
