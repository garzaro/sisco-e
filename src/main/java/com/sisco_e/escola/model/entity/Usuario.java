package com.sisco_e.escola.model.entity;

import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;
import org.hibernate.envers.Audited;

@Audited
@AllArgsConstructor
@NoArgsConstructor
@Getter
@Setter
@Builder
@EqualsAndHashCode(of = "uuid")
@Entity
@Table(name = "tb_usuario",  schema = "siscoescola")
public class Usuario {
	@Id
	@GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "uuid_usuario")
    private UUID uuid;

    @Column(name = "nome_completo", nullable = false, columnDefinition = "CHARACTER VARYING(120)")
    private String nomeCompleto;
    	
    @Column(name = "username", nullable = false, columnDefinition = "CHARACTER VARYING(120)")
    private String username;

    @Column(name = "cpf", unique = true, columnDefinition = "CHARACTER VARYING(11)")
	private String cpf;	
	
	@Column(name = "email", nullable = false, unique = true, columnDefinition = "CHARACTER VARYING(120)")
	private String email;
	
	@Column(name = "password", nullable = false, columnDefinition = "CHARACTER VARYING(255)")
	private String password;

	@Enumerated(EnumType.STRING)
	private Roles role;
	
	@CreationTimestamp
    @Column(nullable = false, updatable = false)
	private Instant dataCadastro;

	@UpdateTimestamp
	@Column(nullable = false, updatable = false)
	private Instant dataAtualizacao;

	@Column(name = "is_ativo")
    private Boolean isAtivo;

//	@ElementCollection(fetch = FetchType.EAGER)
//	@CollectionTable(name = "usuario_roles", schema = "escola", joinColumns = @JoinColumn(name = "usuario_id"))
//	@Column(name = "role")
//	@Builder.Default
//	private Set<String> roles = new HashSet<>();
	

}
