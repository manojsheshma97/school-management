package dev.school;

import org.springframework.boot.context.properties.ConfigurationProperties;

/** @param demo fills an empty database with made-up people and shows their sign-in details */
@ConfigurationProperties("school")
record SchoolProperties(String name, boolean demo, String demoPassword) {
}
