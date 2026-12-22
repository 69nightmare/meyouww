import assert from 'node:assert/strict'
import { generateKeyPairSync, diffieHellman, createPublicKey, createCipheriv, createDecipheriv, hkdfSync, randomBytes } from 'node:crypto'
export function phone(qr,expected='web1') {
  const [app,version,id,expiry,key] = qr.split(':')
  assert.equal(app,'meyouww')
  assert.equal(version,expected)
  assert.ok(expiry > Date.now() && expiry <= Date.now()+120000)
  const topic = 'realtime:mw-'+id
  const {publicKey,privateKey} = generateKeyPairSync('ec',{namedCurve:'prime256v1'})
  const secret = diffieHellman({privateKey, publicKey:createPublicKey({key:Buffer.from(key,'base64'),format:'der',type:'spki'})})
  const aes = hkdfSync('sha256',secret,topic,'meyouww-web-v'+version.at(-1),32)
  let n=0
  return {
    encode(message) {
      const iv = randomBytes(12)
      const cipher = createCipheriv('aes-256-gcm',aes,iv)
      cipher.setAAD(Buffer.from(topic+':phone:'+(++n)))
      const body = Buffer.concat([cipher.update(JSON.stringify(message)),cipher.final(),cipher.getAuthTag()])
      return {n,iv:iv.toString('base64'),body:body.toString('base64'),key:publicKey.export({type:'spki',format:'der'}).toString('base64')}
    },
    decode(frame) {
      const data = Buffer.from(frame.body,'base64')
      const c = createDecipheriv('aes-256-gcm',aes,Buffer.from(frame.iv,'base64'))
      c.setAAD(Buffer.from(topic+':web:'+frame.n))
      c.setAuthTag(data.subarray(-16))
      return JSON.parse(Buffer.concat([c.update(data.subarray(0,-16)),c.final()]).toString())
    }
  }
}


// Synthetic equivalent of Android BackupManifest and MediaCrypto.encrypt.
export function driveBackup(owner,peer){
 const key=randomBytes(32),nonce=randomBytes(12),cipher=createCipheriv('aes-256-gcm',key,nonce)
 const chat='cc444444-4444-4444-8444-444444444444'
 const manifest={owner,createdAt:1700000000000,conversations:[{id:chat,peerId:peer}],
  messages:Array.from({length:125},(_,i)=>({
   id:'drive-'+i,conversationId:chat,fromMe:false,senderId:peer,
   kind:i===124?'hidden_art':'text',text:'From backup '+i,
   deleted:i===123,seq:i,sentAt:1699999900000+i*100,starred:i===2,saved:i===3
  }))}
 const blob=Buffer.concat([nonce,cipher.update(JSON.stringify(manifest),'utf8'),cipher.final(),cipher.getAuthTag()])
 return {key:key.toString('base64'),blob,manifest}
}
