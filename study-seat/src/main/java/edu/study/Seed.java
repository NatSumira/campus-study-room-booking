package edu.study;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.*;
import org.springframework.security.crypto.password.PasswordEncoder;
import java.util.List;

@Configuration
class Seed {
    @Bean CommandLineRunner initialize(Accounts users, Rooms rooms, PasswordEncoder encoder,
            @Value("${app.demo}") boolean demo, @Value("${app.admin-password}") String adminPassword) {
        return args -> {
            if(!users.existsById("admin")) {
                if(adminPassword.length()<8) throw new IllegalArgumentException("管理员密码至少 8 位");
                users.save(new Account("admin",encoder.encode(adminPassword),"ADMIN"));
            }
            if(demo && !users.existsById("student"))
                users.save(new Account("student",encoder.encode("Study1234"),"STUDENT"));
            if(rooms.count()==0) rooms.saveAll(List.of(
                new Room("静思阅览室","图书馆北楼 201",36),
                new Room("知行自习室","文汇楼 305",24),
                new Room("明理研习室","理科楼 A102",30)));
        };
    }
}
