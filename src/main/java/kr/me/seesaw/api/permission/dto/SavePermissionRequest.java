package kr.me.seesaw.api.permission.dto;

import lombok.Data;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Max;
import kr.me.seesaw.core.support.pattern.PatternMatcher;

import java.io.Serializable;

@Data
public class SavePermissionRequest implements Serializable {

    @NotBlank
    @Pattern(regexp = PatternMatcher.UUID_V4)
    private String targetId;

    @NotBlank
    @Pattern(regexp = PatternMatcher.UUID_V4)
    private String roleId;

    @Min(0)
    @Max(31)
    private int mask;

}
