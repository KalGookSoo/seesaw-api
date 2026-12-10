package kr.me.seesaw.api.role;

import kr.me.seesaw.api.role.dto.RoleResponse;

import java.util.List;

public interface RoleService {

    List<RoleResponse> getAllRoles();

    RoleResponse getRole(String name);

}
