package io.github.kaltsitaiyou.citylink.mapper;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

@Mapper
public interface RoleMapper {

    // 根据用户 ID 查询角色；用户不存在时返回 null。
    @Select("SELECT role FROM app_user WHERE id = #{id}")
    String findRoleById(@Param("id") long id);

    // 统计用户总数。
    @Select("SELECT COUNT(*) FROM app_user")
    long countUsers();

    // 更新指定用户的角色；返回受影响的行数。
    @Update("UPDATE app_user SET role = #{role} WHERE id = #{id}")
    int updateRole(
            @Param("id") long id,
            @Param("role") String role);
}