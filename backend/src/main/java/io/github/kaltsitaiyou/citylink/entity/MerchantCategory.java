package io.github.kaltsitaiyou.citylink.entity;

/**
 * 一条门店分类数据。
 *
 * MyBatis 查询数据库后创建这个对象并设置字段；
 * Spring MVC 最后把它作为 JSON 返回给调用方。
 */
public class MerchantCategory {

    private Long id;
    private String name;

    // 以下访问方法让 MyBatis 写入字段，也让 JSON 序列化读取字段。
    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }
}