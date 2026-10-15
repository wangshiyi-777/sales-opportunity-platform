package com.company.sales.framework.mybatis.core.type;

import org.apache.ibatis.type.BaseTypeHandler;
import org.apache.ibatis.type.JdbcType;

import java.sql.CallableStatement;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;

/**
 * 带前缀的加密字段：写入时加密并加上 {@code enc:} 前缀；读取时有前缀才解密，没有前缀按明文原样返回。
 *
 * <p>用于把原来明文存储的密钥平滑改为加密存储：升级后旧的明文仍能读，启动时再统一加密
 * （见各模块的密钥加密迁移）。密钥取自 {@code mybatis-plus.encryptor.password}，与 {@link EncryptTypeHandler} 相同。
 */
public class PrefixedEncryptTypeHandler extends BaseTypeHandler<String> {

    public static final String PREFIX = "enc:";

    @Override
    public void setNonNullParameter(PreparedStatement ps, int i, String parameter, JdbcType jdbcType) throws SQLException {
        ps.setString(i, encrypt(parameter));
    }

    @Override
    public String getNullableResult(ResultSet rs, String columnName) throws SQLException {
        return decrypt(rs.getString(columnName));
    }

    @Override
    public String getNullableResult(ResultSet rs, int columnIndex) throws SQLException {
        return decrypt(rs.getString(columnIndex));
    }

    @Override
    public String getNullableResult(CallableStatement cs, int columnIndex) throws SQLException {
        return decrypt(cs.getString(columnIndex));
    }

    /** 加密并加前缀；已加密的不重复加密；空串原样 */
    public static String encrypt(String raw) {
        if (raw == null || raw.isEmpty() || raw.startsWith(PREFIX)) {
            return raw;
        }
        return PREFIX + EncryptTypeHandler.encrypt(raw);
    }

    /** 有前缀才解密，否则视为旧的明文 */
    public static String decrypt(String value) {
        if (value == null || !value.startsWith(PREFIX)) {
            return value;
        }
        return EncryptTypeHandler.decryptValue(value.substring(PREFIX.length()));
    }
}
