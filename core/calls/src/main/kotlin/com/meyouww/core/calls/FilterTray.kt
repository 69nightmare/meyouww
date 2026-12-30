package com.meyouww.core.calls

import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.*
import com.meyouww.core.designsystem.theme.MeyouwwTheme

@Composable private fun Face(filter:Filter,modifier:Modifier) {
    val res=LocalContext.current.resources
    when {
        filter==Filter.None -> Box(modifier,contentAlignment=Alignment.Center) { Text("✕",color=Color.White,fontSize=22.sp) }
        filter.art<0 -> { val b=remember(filter) { WhityArt.bitmap(res,filter.art,WhityArt.phase(System.currentTimeMillis())).asImageBitmap() };Image(b,null,modifier,contentScale=ContentScale.Fit) }
        else -> Image(painterResource(filter.art),null,modifier,contentScale=ContentScale.Fit)
    }
}
/** The filters in a row above the call's buttons. The picture itself is the preview. */
@Composable internal fun FilterTray(now:Filter,snow:Boolean,both:Boolean,pick:(Filter)->Unit,snowing:(Boolean)->Unit,booth:()->Unit) {
    val crayon=MeyouwwTheme.crayon
    LazyRow(Modifier.fillMaxWidth(),contentPadding=PaddingValues(horizontal=14.dp),horizontalArrangement=Arrangement.spacedBy(8.dp)) {
        if(both) item { Round("Photo booth",false,crayon.red,booth) { Text("📸",fontSize=28.sp) } }
        // A switch of its own: it snows on whatever else is on.
        item { Round("Let it snow",snow,Color(0xff7fb4e8),{ snowing(!snow) }) { Text("❄️",fontSize=27.sp) } }
        items(Filter.entries) { f-> Round(f.label,f==now,Color(0xd0382b50),{ pick(f) }) { Face(f,Modifier.size(42.dp)) } }
    }
}
@Composable private fun Round(label:String,on:Boolean,face:Color,action:()->Unit,content:@Composable ()->Unit) {
    Column(Modifier.width(72.dp).clip(RoundedCornerShape(20.dp)).clickable(role=Role.Button,onClick=action).semantics(mergeDescendants=true) { selected=on }.padding(vertical=4.dp),horizontalAlignment=Alignment.CenterHorizontally) {
        Box(Modifier.size(60.dp).border(if(on)3.dp else 0.dp,if(on)Color.White else Color.Transparent,CircleShape).padding(if(on)4.dp else 0.dp).background(face,CircleShape),contentAlignment=Alignment.Center) { content() }
        Text(label,Modifier.padding(top=4.dp),color=Color.White,fontSize=11.sp,lineHeight=13.sp,fontWeight=FontWeight.Bold,textAlign=TextAlign.Center,maxLines=2,minLines=2,
            style=LocalTextStyle.current.copy(shadow=Shadow(Color.Black.copy(.7f),blurRadius=6f)))
    }
}
/** Three, two, one, and a white flash. */
@Composable internal fun BoothCount(text:String,modifier:Modifier) {
    if(text.isEmpty())return
    if(text=="flash") { Box(modifier.background(Color.White.copy(.85f)));return }
    val pop=remember(text) { Animatable(1.5f) }
    LaunchedEffect(text) { pop.animateTo(1f,tween(280)) }
    Box(modifier,contentAlignment=Alignment.Center) {
        Text(text,Modifier.scale(pop.value).semantics { liveRegion=LiveRegionMode.Assertive },color=Color.White,fontSize=150.sp,fontWeight=FontWeight.Black,style=LocalTextStyle.current.copy(shadow=Shadow(Color(0xff962350),blurRadius=30f)))
    }
}
