package com.salomon.intranet.guides;

import com.salomon.intranet.auth.StaffAuthController;
import tools.jackson.databind.ObjectMapper;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.http.*;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import java.io.IOException;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.*;

@RestController
@RequestMapping("/api/v1/remission-guides")
public class RemissionGuideController {
    private final JdbcTemplate jdbc;
    private final StaffAuthController auth;
    private final ObjectMapper mapper;
    public RemissionGuideController(JdbcTemplate jdbc, StaffAuthController auth, ObjectMapper mapper) {
        this.jdbc=jdbc; this.auth=auth; this.mapper=mapper;
    }
    public record GuideInput(UUID requestId, Map<String,String> fields, List<Map<String,String>> items) {}
    public record Guide(long id,String number,String createdAt,String createdBy,GuideInput data) {}
    public record Summary(long id,String number,String createdAt,String createdBy,String issueDate,String transferDate,String sender,String recipient,String plate) {}
    public record Listing(List<Summary> guides,boolean hasMore) {}
    private static final Set<String> KEYS=Set.of("issueDate","transferDate","originAddress","originDistrict","originProvince","originDepartment","destinationAddress","destinationDistrict","destinationProvince","destinationDepartment","senderName","senderRuc","senderDni","recipientName","recipientRuc","recipientDni","vehicleBrand","plate","certificate","driverName","driverLicense","subcontracted","subcontractRuc","subcontractName","payerRuc","payerDocument","payerName","clientName","observations");
    private static final Set<String> ITEM_KEYS=Set.of("description","unit","quantity","weight","cost");
    private static final List<String> REQUIRED=List.of("issueDate","transferDate","originAddress","originDistrict","originProvince","originDepartment","destinationAddress","destinationDistrict","destinationProvince","destinationDepartment","senderName","recipientName","vehicleBrand","plate");
    private StaffAuthController.StaffUser viewer(String token) {
        var user=auth.me(token);
        if(!Set.of("SA","ADMIN","RECEPCION").contains(user.role())) throw new ResponseStatusException(HttpStatus.FORBIDDEN,"Acceso restringido");
        return user;
    }
    static String number(long id){return "INT-"+String.format(Locale.ROOT,"%06d",id);}
    private static void invalid(){throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Revisa los datos de la guía");}
    private static String v(Map<String,String> m,String k){return m.getOrDefault(k,"");}
    private static boolean digits(String s,int length){return s.isEmpty()||s.matches("[0-9]{"+length+"}");}
    private static boolean decimal(String s){return s.matches("[0-9]{1,9}(\\.[0-9]{1,3})?");}
    private static void validate(GuideInput in){
        if(in==null||in.requestId()==null||in.fields()==null||in.items()==null||in.items().isEmpty()||in.items().size()>40) invalid();
        var f=in.fields();
        if(!KEYS.containsAll(f.keySet()))invalid();
        for(var e:f.entrySet())if(e.getValue()==null||e.getValue().length()>(e.getKey().equals("observations")?300:120))invalid();
        for(String k:REQUIRED)if(v(f,k).isBlank())invalid();
        try{
            var issue=LocalDate.parse(v(f,"issueDate"));var transfer=LocalDate.parse(v(f,"transferDate"));
            if(issue.isAfter(LocalDate.now(ZoneId.of("America/Lima")))||transfer.isBefore(issue)||issue.getYear()<2000||transfer.getYear()>2100)invalid();
        }catch(java.time.DateTimeException ex){invalid();}
        for(String prefix:List.of("sender","recipient")){
            String r=v(f,prefix+"Ruc"),d=v(f,prefix+"Dni");
            if((r.isEmpty()&&d.isEmpty())||!digits(r,11)||!digits(d,8))invalid();
        }
        if(!digits(v(f,"payerRuc"),11)||!digits(v(f,"subcontractRuc"),11))invalid();
        if(!Set.of("","true","false").contains(v(f,"subcontracted")))invalid();
        if("true".equals(v(f,"subcontracted"))&&(v(f,"subcontractRuc").isBlank()||v(f,"subcontractName").isBlank()))invalid();
        for(var item:in.items()){
            if(item==null||!ITEM_KEYS.containsAll(item.keySet()))invalid();
            for(var e:item.entrySet())if(e.getValue()==null||e.getValue().length()>(e.getKey().equals("description")?120:24))invalid();
            String quantity=v(item,"quantity"),weight=v(item,"weight"),cost=v(item,"cost");
            if(v(item,"description").isBlank()||v(item,"unit").isBlank()||!decimal(quantity)||new java.math.BigDecimal(quantity).signum()<=0||(!weight.isEmpty()&&!decimal(weight))||(!cost.isEmpty()&&!decimal(cost)))invalid();
        }
    }
    @GetMapping("/company")
    public GuideCompany company(@RequestHeader(value="Authorization",required=false) String token){
        viewer(token);
        return GuideCompany.current();
    }
    @GetMapping
    public Listing list(@RequestHeader(value="Authorization",required=false) String token,@RequestParam(name="page",defaultValue="0") int page){
        viewer(token);
        if(page<0||page>100000)invalid();
        var rows=jdbc.query("""
            SELECT id,created_at::text AS created_at,actor_username,
            data->'fields'->>'issueDate' AS issue_date,data->'fields'->>'transferDate' AS transfer_date,
            data->'fields'->>'senderName' AS sender,data->'fields'->>'recipientName' AS recipient,data->'fields'->>'plate' AS plate
            FROM intra.remission_guides ORDER BY id DESC LIMIT 51 OFFSET ?
            """,(rs,i)->new Summary(rs.getLong("id"),number(rs.getLong("id")),rs.getString("created_at"),rs.getString("actor_username"),rs.getString("issue_date"),rs.getString("transfer_date"),rs.getString("sender"),rs.getString("recipient"),rs.getString("plate")),page*50L);
        return new Listing(rows.subList(0,Math.min(50,rows.size())),rows.size()>50);
    }
    private Guide load(long id){
        return jdbc.query("SELECT id,created_at::text AS created_at,actor_username,data::text AS data FROM intra.remission_guides WHERE id=?",
            (rs,i)->new Guide(rs.getLong("id"),number(rs.getLong("id")),rs.getString("created_at"),rs.getString("actor_username"),mapper.readValue(rs.getString("data"),GuideInput.class)),id)
            .stream().findFirst().orElseThrow(()->new ResponseStatusException(HttpStatus.NOT_FOUND,"Guía no encontrada"));
    }
    @PostMapping
    @Transactional
    public Guide create(@RequestHeader(value="Authorization",required=false) String token,@RequestHeader(value="X-Guide-Actor",required=false) String actor,@RequestBody GuideInput input){
        var user=viewer(token);
        if(!String.valueOf(user.id()).equals(actor))throw new ResponseStatusException(HttpStatus.CONFLICT,"La sesión cambió");
        validate(input);
        jdbc.update("""
            INSERT INTO intra.remission_guides(actor_id,actor_username,request_id,data)
            VALUES(?,?,?,CAST(? AS jsonb)) ON CONFLICT(actor_id,request_id) DO NOTHING
            """,user.id(),user.username(),input.requestId(),mapper.writeValueAsString(input));
        Long id=jdbc.queryForObject("SELECT id FROM intra.remission_guides WHERE actor_id=? AND request_id=?",Long.class,user.id(),input.requestId());
        var result=load(Objects.requireNonNull(id));
        if(!result.data().equals(input))throw new ResponseStatusException(HttpStatus.CONFLICT,"La solicitud ya fue utilizada con otros datos");
        return result;
    }
    @GetMapping("/{id}/pdf")
    public ResponseEntity<byte[]> download(@RequestHeader(value="Authorization",required=false) String token,@PathVariable("id") long id) throws IOException {
        viewer(token);
        var guide=load(id);
        return ResponseEntity.ok().contentType(MediaType.APPLICATION_PDF)
            .header(HttpHeaders.CONTENT_DISPOSITION,ContentDisposition.attachment().filename("guia-"+guide.number()+".pdf").build().toString())
            .cacheControl(CacheControl.noStore()).body(RemissionGuidePdf.render(guide));
    }
}
