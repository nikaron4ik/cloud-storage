package gsu.cloudstorage.server.user;

import gsu.cloudstorage.api.dto.ErrorCode;
import gsu.cloudstorage.api.dto.UserDto;
import gsu.cloudstorage.server.common.UnauthorizedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

@Service
public class UserService {

    private final UserRepository userRepository;

    public UserService(UserRepository userRepository) {
        this.userRepository = userRepository;
    }

    @Transactional(readOnly = true)
    public UserDto getProfile(UUID userId) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new UnauthorizedException(ErrorCode.AUTH_TOKEN_INVALID));

        return new UserDto(user.getId(), user.getEmail(), user.getDisplayName(),
                    user.getQuotaBytes(), user.getUsedBytes());
    }
}
