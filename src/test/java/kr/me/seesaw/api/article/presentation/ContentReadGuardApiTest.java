package kr.me.seesaw.api.article.presentation;

import jakarta.persistence.EntityManager;
import kr.me.seesaw.core.domain.article.Article;
import kr.me.seesaw.core.domain.attachment.Attachment;
import kr.me.seesaw.core.domain.category.Category;
import kr.me.seesaw.core.domain.category.CategoryType;
import kr.me.seesaw.core.domain.category.CategoryAuthority;
import kr.me.seesaw.core.domain.category.CategoryAuthorityName;
import kr.me.seesaw.core.domain.mapping.RoleMapping;
import kr.me.seesaw.core.domain.role.Role;
import kr.me.seesaw.core.domain.role.RoleName;
import kr.me.seesaw.core.domain.reply.Reply;
import kr.me.seesaw.core.domain.site.Site;
import kr.me.seesaw.core.domain.user.User;
import kr.me.seesaw.core.support.file.FileManager;
import kr.me.seesaw.framework.TestDataInitializerConfig;
import kr.me.seesaw.framework.security.JwtTokenProvider;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.io.ByteArrayInputStream;
import java.util.List;

import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@ActiveProfiles("test")
@AutoConfigureMockMvc
@Import(TestDataInitializerConfig.class)
@SpringBootTest(properties = "kr.me.seesaw.content-access-policy-enabled=true")
@Transactional
class ContentReadGuardApiTest {
    @Autowired MockMvc mvc;
    @Autowired EntityManager em;
    @Autowired JwtTokenProvider tokens;
    @MockitoBean FileManager fileManager;

    @Test
    void 댓글과_첨부파일의_직접_접근은_원본_글_권한을_따르고_사이트_이미지는_유지된다() throws Exception {
        Site site = em.createQuery("select s from Site s where s.domainName='test1.local'", Site.class).getSingleResult();
        User owner = em.createQuery("select u from User u where u.username='user'", User.class).getSingleResult();
        User manager = em.createQuery("select u from User u where u.username='manager'", User.class).getSingleResult();
        User other = new User(); other.setUsername("another-member"); em.persist(other);
        Role role = em.createQuery("select r from Role r where r.name='ROLE_USER'", Role.class).getSingleResult();
        RoleMapping mapping = new RoleMapping(); mapping.setUser(other); mapping.setSite(site); mapping.setRole(role); em.persist(mapping);
        Category category = new Category(); category.setSite(site); category.setName("상담"); category.setType(CategoryType.BOARD); category.setSequence(0); category.setExposed(true); em.persist(category);
        Article article = new Article(); article.setCategory(category); article.setTitle("비공개 글"); article.setContent("본문"); article.setExposed(true); em.persist(article); em.flush();
        String articleId = article.getId();
        em.createNativeQuery("update tb_article set created_by = :author where id = :id").setParameter("author", "user").setParameter("id", articleId).executeUpdate();
        Reply reply = new Reply(); reply.setArticle(article); reply.setContent("상담 댓글"); reply.setExposed(true); em.persist(reply); em.flush();
        em.createNativeQuery("update tb_reply set created_by = :author where id = :id").setParameter("author", "another-member").setParameter("id", reply.getId()).executeUpdate();
        Attachment file = new Attachment(); file.setReferenceId(articleId); file.setPathName("/attachments"); file.setName("file.txt"); file.setOriginalName("file.txt"); file.setMimeType("text/plain"); file.setSize(4); em.persist(file);
        Attachment replyFile = new Attachment(); replyFile.setReferenceId(reply.getId()); replyFile.setPathName("/attachments"); replyFile.setName("reply.txt"); replyFile.setOriginalName("reply.txt"); replyFile.setMimeType("text/plain"); replyFile.setSize(4); em.persist(replyFile);
        Attachment profile = new Attachment(); profile.setReferenceId(site.getId()); profile.setPathName("/profiles"); profile.setName("profile.png"); profile.setOriginalName("profile.png"); profile.setMimeType("image/png"); profile.setSize(4); em.persist(profile); em.flush();
        String fileId = file.getId(), replyFileId = replyFile.getId(), replyId = reply.getId(), profileId = profile.getId(), siteId = site.getId(), categoryId = category.getId();
        String ownerToken = "Bearer " + tokens.generateTokenInfo(owner.getUsername(), owner.getId(), List.of("ROLE_USER"), JwtTokenProvider.Purpose.WEB, siteId).accessToken();
        String otherToken = "Bearer " + tokens.generateTokenInfo(other.getUsername(), other.getId(), List.of("ROLE_USER"), JwtTokenProvider.Purpose.WEB, siteId).accessToken();
        String managerToken = "Bearer " + tokens.generateTokenInfo(manager.getUsername(), manager.getId(), List.of("ROLE_MANAGER"), JwtTokenProvider.Purpose.WEB, siteId).accessToken();
        em.clear();
        org.junit.jupiter.api.Assertions.assertEquals("user", em.find(Article.class, articleId).getCreatedBy());
        org.junit.jupiter.api.Assertions.assertEquals(1L, em.createQuery("select count(m) from RoleMapping m where m.user.id=:user and m.site.id=:site and m.role.name='ROLE_USER'", Long.class).setParameter("user", owner.getId()).setParameter("site", siteId).getSingleResult());
        when(fileManager.read(anyString())).thenAnswer(invocation -> new ByteArrayInputStream("test".getBytes()));
        when(fileManager.read(anyString(), anyLong(), anyLong())).thenAnswer(invocation -> new ByteArrayInputStream("te".getBytes()));

        for (String path : List.of("/api/attachments/" + fileId, "/api/attachments/" + fileId + "/download", "/api/attachments/" + replyFileId, "/api/attachments/download-zip?articleId=" + articleId, "/api/attachments?referenceId=" + articleId, "/api/replies?articleId=" + articleId)) {
            mvc.perform(get(path)).andExpect(status().isForbidden());
            mvc.perform(get(path).header("Authorization", otherToken)).andExpect(status().isForbidden());
            mvc.perform(get(path).header("Authorization", ownerToken)).andExpect(status().isOk());
            mvc.perform(get(path).header("Authorization", managerToken)).andExpect(status().isOk());
        }
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart("/api/replies/{id}", replyId)
                .param("content", "수정").param("exposed", "true").header("Authorization", otherToken)).andExpect(status().isForbidden());
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete("/api/replies/{id}", replyId)
                .header("Authorization", otherToken)).andExpect(status().isForbidden());
        mvc.perform(get("/api/attachments/{id}", fileId).header("Range", "bytes=0-1")).andExpect(status().isForbidden());
        mvc.perform(get("/api/attachments/{id}", fileId).header("Range", "bytes=0-1").header("Authorization", ownerToken)).andExpect(status().isPartialContent());
        mvc.perform(get("/api/attachments/{id}", profileId)).andExpect(status().isOk());

        Category reloaded = em.find(Category.class, categoryId);
        em.persist(new CategoryAuthority(reloaded, RoleName.ROLE_USER, CategoryAuthorityName.ARTICLE_READ));
        em.persist(new CategoryAuthority(reloaded, RoleName.ROLE_ANONYMOUS, CategoryAuthorityName.ARTICLE_READ));
        em.flush(); em.clear();
        mvc.perform(get("/api/attachments/{id}", fileId)).andExpect(status().isOk());
        mvc.perform(get("/api/attachments/{id}", fileId).header("Authorization", otherToken)).andExpect(status().isOk());

        reloaded = em.find(Category.class, categoryId); reloaded.setExposed(false); em.flush(); em.clear();
        mvc.perform(get("/api/attachments/{id}", fileId)).andExpect(status().isForbidden());
        mvc.perform(get("/api/attachments/{id}", fileId).header("Authorization", otherToken)).andExpect(status().isForbidden());
        mvc.perform(get("/api/attachments/{id}", fileId).header("Authorization", ownerToken)).andExpect(status().isOk());
        mvc.perform(get("/api/attachments/{id}", fileId).header("Authorization", managerToken)).andExpect(status().isOk());

        RoleMapping ownerMembership = em.createQuery("select m from RoleMapping m where m.user.id=:user and m.site.id=:site and m.role.name='ROLE_USER'", RoleMapping.class).setParameter("user", owner.getId()).setParameter("site", siteId).getSingleResult();
        em.remove(ownerMembership); em.flush(); em.clear();
        mvc.perform(get("/api/attachments/{id}", fileId).header("Authorization", ownerToken)).andExpect(status().isForbidden());
    }

    @Test
    void 공개_조회는_무효_토큰이면_익명으로_처리하고_인증_필요_API는_401을_유지한다() throws Exception {
        Site site = em.createQuery("select s from Site s where s.domainName='test1.local'", Site.class).getSingleResult();
        Attachment profile = new Attachment(); profile.setReferenceId(site.getId()); profile.setPathName("/profiles"); profile.setName("profile.png"); profile.setOriginalName("profile.png"); profile.setMimeType("image/png"); profile.setSize(4); em.persist(profile); em.flush();
        when(fileManager.read(anyString())).thenAnswer(invocation -> new ByteArrayInputStream("test".getBytes()));

        mvc.perform(get("/api/attachments/{id}", profile.getId()).header("Authorization", "Bearer invalid-token")).andExpect(status().isOk());
        mvc.perform(get("/api/attachments/{id}", profile.getId()).cookie(new jakarta.servlet.http.Cookie("SEESAW_ACCESS_TOKEN", "invalid-token"))).andExpect(status().isOk());
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete("/api/attachments/{id}", profile.getId())
                .header("Authorization", "Bearer invalid-token")).andExpect(status().isUnauthorized());
    }
}
