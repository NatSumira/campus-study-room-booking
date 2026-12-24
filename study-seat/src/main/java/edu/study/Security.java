package edu.study;

import java.util.*;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.springframework.context.annotation.*;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.core.userdetails.*;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;

@Configuration
class Security {
    @Bean BCryptPasswordEncoder encoder() { return new BCryptPasswordEncoder(); }

    @Bean UserDetailsService users(Accounts accounts) {
        return name -> {
            var a=accounts.findById(name.toLowerCase(Locale.ROOT))
                .orElseThrow(() -> new UsernameNotFoundException("账号或密码错误"));
            return User.withUsername(a.username).password(a.password).roles(a.role).build();
        };
    }

    private void reply(HttpServletResponse response, int code, String message) throws IOException {
        response.setStatus(code);
        response.setContentType("application/json;charset=UTF-8");
        response.getWriter().write("{\"message\":\""+message+"\"}");
    }

    @Bean SecurityFilterChain chain(HttpSecurity http) throws Exception {
        return http.authorizeHttpRequests(a -> a
            .requestMatchers("/","/index.html","/assets/**","/api/token","/api/register","/error").permitAll()
            .requestMatchers("/api/admin/**").hasRole("ADMIN")
            .requestMatchers("/api/bookings","/api/bookings/**").hasRole("STUDENT")
            .anyRequest().authenticated())
            .exceptionHandling(e -> e
                .authenticationEntryPoint((q,r,x)->reply(r,401,"请先登录"))
                .accessDeniedHandler((q,r,x)->reply(r,403,"无权操作或会话已过期，请刷新页面")))
            .formLogin(f -> f.loginProcessingUrl("/api/login")
                .successHandler((q,r,a)->reply(r,200,"登录成功"))
                .failureHandler((q,r,x)->reply(r,401,"账号或密码错误")).permitAll())
            .logout(l -> l.logoutUrl("/api/logout").logoutSuccessHandler((q,r,a)->reply(r,200,"已退出")))
            .build();
    }
}
