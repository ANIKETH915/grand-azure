package com.grandazure.backend.service;

import com.grandazure.backend.security.AuthConfiguration;
import java.time.Instant;
import java.util.*;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.core.*;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
@Profile("postgres")
public class AuthService {
    public record Identity(String subject,String role,String fullName,boolean mustChangePassword) {}
    /** The signed-in account with its hotel. "hotelId" is what the hotel's staff type to sign in. */
    public record Profile(String subject,String role,String fullName,boolean mustChangePassword,String username,String hotelId,String hotelName) {}
    public record LoginResult(String accessToken,String tokenType,long expiresIn,Profile account) {}
    private record Account(Identity identity,String hash,boolean active,long version) {}
    private final JdbcTemplate jdbc;
    private final PasswordEncoder passwords;
    private final JwtEncoder tokens;
    // A sign-in for a name that does not exist takes as long as any other. Same cost as real passwords; the
    // password behind it was random and thrown away. Kept here because working one out delays every start.
    private static final String NOBODY="$2a$12$3PrGZcLsnyMPsmpDvxiSWOzdXIXLYRKhWLFX3LCe5J7Sc6iHAVyd2";
    private static final long WINDOW_NANOS=60_000_000_000L;
    private static final int MAX_BUCKETS=4096;
    private static final int MAX_PER_IP=40;
    private static final int MAX_PER_IP_ACCOUNT=20;
    private static final class Bucket {
        long windowStart;
        int count;
        Bucket(long windowStart) { this.windowStart=windowStart; }
    }
    // Single-node in-memory partitioned rate limiter (client IP + (IP, identifier)).
    // Note: multi-instance deployments require an edge proxy / shared store rate limiter.
    private final Map<String,Bucket> buckets=new LinkedHashMap<>(256,0.75f,true) {
        @Override protected boolean removeEldestEntry(Map.Entry<String,Bucket> e) { return size()>MAX_BUCKETS; }
    };
    public AuthService(JdbcTemplate jdbc,PasswordEncoder passwords,JwtEncoder tokens) {
        this.jdbc=jdbc; this.passwords=passwords; this.tokens=tokens;
    }
    public synchronized void throttle(String bucketKey) { throttle(bucketKey, 30); }
    private synchronized void throttle(String bucketKey, int maxAttempts) {
        long now=System.nanoTime();
        pruneExpired(now);
        String key=(bucketKey==null || bucketKey.isBlank())?"_anon":bucketKey.strip().toLowerCase(Locale.ROOT);
        Bucket b=buckets.computeIfAbsent(key, k->new Bucket(now));
        if(now-b.windowStart>=WINDOW_NANOS) {
            b.windowStart=now;
            b.count=0;
        }
        if(b.count>=maxAttempts) throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS);
        b.count++;
    }
    synchronized void throttleLogin(String clientIp, String identifier) {
        long now=System.nanoTime();
        pruneExpired(now);
        String ip=(clientIp==null || clientIp.isBlank())?"_local":clientIp.strip().toLowerCase(Locale.ROOT);
        String user=(identifier==null || identifier.isBlank())?"_anon":identifier.strip().toLowerCase(Locale.ROOT);
        String ipKey="ip:"+ip;
        String ipUserKey="ipuser:"+ip+":"+user;
        Bucket ipBucket=buckets.computeIfAbsent(ipKey, k->new Bucket(now));
        if(now-ipBucket.windowStart>=WINDOW_NANOS) { ipBucket.windowStart=now; ipBucket.count=0; }
        Bucket ipUserBucket=buckets.computeIfAbsent(ipUserKey, k->new Bucket(now));
        if(now-ipUserBucket.windowStart>=WINDOW_NANOS) { ipUserBucket.windowStart=now; ipUserBucket.count=0; }
        if(ipBucket.count>=MAX_PER_IP || ipUserBucket.count>=MAX_PER_IP_ACCOUNT) {
            throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS);
        }
        ipBucket.count++;
        ipUserBucket.count++;
    }
    private void pruneExpired(long now) {
        if(buckets.size()<MAX_BUCKETS) return;
        Iterator<Map.Entry<String,Bucket>> it=buckets.entrySet().iterator();
        while(it.hasNext()) {
            if(now-it.next().getValue().windowStart>=WINDOW_NANOS) it.remove();
        }
    }
    private static ResponseStatusException invalid() { return new ResponseStatusException(HttpStatus.BAD_REQUEST); }
    private static ResponseStatusException unauthorized() { return new ResponseStatusException(HttpStatus.UNAUTHORIZED); }
    private static String name(String n) {
        if(n==null || n.isBlank() || n.length()>120 || n.codePoints().anyMatch(Character::isISOControl)) throw invalid();
        return n.strip();
    }
    private static String username(String u) {
        if(u==null || !u.strip().matches("[a-zA-Z0-9_.-]{3,80}")) throw invalid();
        return u.strip().toLowerCase(Locale.ROOT);
    }
    /** `hotel` is "" for the tables in use, or a schema name from HotelWorkspaces with a dot. */
    private List<Account> staffBy(String hotel,String owner,String where,Object arg) {
        return jdbc.query("SELECT staff_id,full_name,password_hash,active,role,must_change_password,session_version FROM "+hotel+"staff_accounts WHERE "+where,
                (rs,i)->new Account(new Identity(owner+"staff:"+rs.getLong(1),rs.getString(5),rs.getString(2),rs.getBoolean(6)),rs.getString(3),rs.getBoolean(4),rs.getLong(7)),arg);
    }
    public LoginResult login(String kind,String identifier,String password) {
        return login(kind,null,identifier,password,"_local");
    }
    public LoginResult login(String kind,String hotel,String identifier,String password,String clientIp) {
        String code=hotel==null?"":hotel.replaceAll("[\\s-]","").toUpperCase(Locale.ROOT);
        throttleLogin(clientIp,code+"/"+identifier);
        if(!Passwords.readable(password)) throw unauthorized();
        List<Account> found=List.of();
        boolean queryOk=false;
        try {
            if("STAFF".equals(kind)) {
                found=find(code,identifier);
                queryOk=true;
            }
        } catch(ResponseStatusException ignored) {}
        Account a=(queryOk && found.size()==1)?found.get(0):null;
        boolean ok=passwords.matches(password,a==null?NOBODY:a.hash());
        if(a==null || !ok || !a.active() || !Set.of("ADMIN","STAFF").contains(a.identity().role())) throw unauthorized();
        return issue(a);
    }
    /**
     * A registered administrator signs in with an email address. Everyone else has a staff ID, which is only
     * unique within a hotel, so it comes with the hotel ID. Without one it means the hotel from before
     * hotels could register, whose accounts keep working as they always did.
     */
    private List<Account> find(String code,String identifier) {
        if(code.isEmpty() && identifier!=null && identifier.contains("@")) {
            String email=identifier.strip().toLowerCase(Locale.ROOT);
            if(email.length()>254) return List.of();
            return jdbc.query("SELECT hotel_id::text,staff_id FROM grandazure_hotels.admin_logins WHERE email=?",(rs,i)->"hotel:"+rs.getString(1)+":staff:"+rs.getLong(2),email)
                    .stream().map(this::bySubject).flatMap(List::stream).toList();
        }
        String user=username(identifier);
        if(code.isEmpty()) return staffBy("public.","","lower(btrim(username))=?",user);
        if(!code.matches("[A-Z0-9]{4,12}")) return List.of();
        List<String> owner=jdbc.queryForList("SELECT CASE WHEN schema_name='public' THEN '' ELSE 'hotel:'||hotel_id||':' END FROM grandazure_hotels.hotels WHERE hotel_code=?",String.class,code);
        if(owner.isEmpty()) return List.of();
        String subject=owner.get(0);
        return staffBy(HotelWorkspaces.schema(subject+"staff:1")+".",subject,"lower(btrim(username))=?",user);
    }
    private List<Account> bySubject(String subject) {
        String local=HotelWorkspaces.localSubject(subject);
        if(!local.matches("staff:[1-9][0-9]{0,18}")) throw badToken();
        long id;
        try { id=Long.parseLong(local.substring(6)); } catch(NumberFormatException ex) { throw badToken(); }
        // The short form means "in the hotel this transaction works in", which a demo or registered hotel sets first.
        return local.equals(subject)?staffBy("","","staff_id=?",id)
                :staffBy(HotelWorkspaces.schema(subject)+".",subject.substring(0,subject.length()-local.length()),"staff_id=?",id);
    }
    /** Signs in an account that has just been created. */
    LoginResult start(String subject) { return issue(account(subject)); }
    private LoginResult issue(Account a) {
        Instant now=Instant.now();
        JwtClaimsSet claims=JwtClaimsSet.builder().issuer(AuthConfiguration.ISSUER).audience(List.of(AuthConfiguration.AUDIENCE))
                .subject(a.identity().subject()).claim("sv",a.version()).issuedAt(now).expiresAt(now.plusSeconds(900)).id(UUID.randomUUID().toString()).build();
        String token=tokens.encode(JwtEncoderParameters.from(JwsHeader.with(MacAlgorithm.HS256).build(),claims)).getTokenValue();
        return new LoginResult(token,"Bearer",900,profile(a.identity().subject()));
    }
    private Account account(String subject) {
        if(subject==null) throw badToken();
        List<Account> found=bySubject(subject);
        if(found.size()!=1 || !found.get(0).active() || !Set.of("ADMIN","STAFF").contains(found.get(0).identity().role())) throw badToken();
        return found.get(0);
    }
    private static OAuth2AuthenticationException badToken() { return new OAuth2AuthenticationException(new OAuth2Error("invalid_token")); }
    /** For a private session only; a demo workspace has no hotel ID. */
    public Profile profile(String subject) {
        Account a=account(subject);
        String s=HotelWorkspaces.schema(subject);
        long id=Long.parseLong(HotelWorkspaces.localSubject(subject).substring(6));
        return jdbc.queryForObject("SELECT u.username,h.hotel_code,(SELECT setting_value FROM "+s+".app_settings WHERE setting_key='hotel_name') FROM grandazure_hotels.hotels h,"+s+".staff_accounts u WHERE h.schema_name=? AND u.staff_id=?",
                (rs,i)->new Profile(subject,a.identity().role(),a.identity().fullName(),a.identity().mustChangePassword(),rs.getString(1),rs.getString(2),rs.getString(3)),s,id);
    }
    public Identity identity(String subject) { return account(subject).identity(); }
    public Collection<GrantedAuthority> authorities(Jwt jwt) {
        Account a=account(jwt.getSubject());
        Object version=jwt.getClaims().get("sv");
        if(!(version instanceof Number n) || n.longValue()!=a.version() || n.doubleValue()!=n.longValue()) throw badToken();
        return List.of(new SimpleGrantedAuthority("ROLE_"+(a.identity().mustChangePassword()?"PASSWORD_CHANGE":a.identity().role())));
    }
    @Transactional
    public void bootstrapAdmin(String user,String fullName,String password) {
        String u=username(user), n=name(fullName); Passwords.chosen(password);
        // Serialize first-account setup across processes. No public staff-registration endpoint.
        jdbc.execute("LOCK TABLE staff_accounts IN SHARE ROW EXCLUSIVE MODE");
        if(jdbc.queryForObject("SELECT count(*) FROM staff_accounts",Long.class)!=0) throw new IllegalStateException("Bootstrap refused: staff accounts already exist. Remove bootstrap environment variables.");
        jdbc.update("INSERT INTO staff_accounts(username,full_name,password_hash,role) VALUES (?,?,?,'ADMIN')",u,n,passwords.encode(password));
    }
}
