package com.zeno.repository;

import com.zeno.entity.SiteFile;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface SiteFileRepository extends JpaRepository<SiteFile, Long> {
    List<SiteFile> findByProjectId(Long projectId);
}
